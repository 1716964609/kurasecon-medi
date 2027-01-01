package com.sunlightjetrans.kurasecon.medi.common

import com.expediagroup.graphql.dataloader.KotlinDataLoaderRegistryFactory
import com.expediagroup.graphql.generator.execution.FunctionDataFetcher
import com.expediagroup.graphql.generator.execution.SimpleKotlinDataFetcherFactoryProvider
import com.expediagroup.graphql.generator.extensions.toGraphQLContext
import com.expediagroup.graphql.server.execution.GraphQLRequestHandler
import com.expediagroup.graphql.server.ktor.GraphQL
import com.expediagroup.graphql.server.ktor.GraphQLConfiguration
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.expediagroup.graphql.server.types.GraphQLRequest
import com.expediagroup.graphql.server.types.GraphQLResponse
import com.expediagroup.graphql.server.types.GraphQLServerError
import graphql.GraphqlErrorBuilder
import graphql.execution.DataFetcherExceptionHandler
import graphql.execution.DataFetcherExceptionHandlerParameters
import graphql.execution.DataFetcherExceptionHandlerResult
import graphql.language.Field
import graphql.language.OperationDefinition
import graphql.parser.Parser
import graphql.schema.DataFetcherFactory
import graphql.schema.DataFetchingEnvironment
import graphql.schema.DataFetchingEnvironmentImpl
import io.ktor.http.HttpHeaders
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.application.plugin
import io.ktor.server.request.header
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import java.util.concurrent.CompletableFuture
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.KParameter
import kotlin.reflect.KType
import kotlin.reflect.full.declaredMemberFunctions
import kotlin.reflect.full.hasAnnotation
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.full.valueParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import io.ktor.http.ContentType
import org.koin.core.Koin
import org.koin.ktor.ext.get
import org.koin.ktor.ext.getKoin
import org.slf4j.LoggerFactory
import tools.jackson.databind.DeserializationFeature
import tools.jackson.module.kotlin.jacksonMapperBuilder

private val log = LoggerFactory.getLogger("com.sunlightjetrans.kurasecon.medi.graphql")

/** ログインしていなくても使える操作に付ける。付いていない操作は、必ずログインを求める。この操作だけのリクエストでは、認証情報を見ない */
@Target(AnnotationTarget.FUNCTION)
annotation class PublicOperation

/** 業務の操作を呼び出す。省ける引数と項目に null が来たときは、省いたときと同じく初期値を使う */
private open class Operation(target: Any?, private val function: KFunction<*>) : FunctionDataFetcher(target, function) {
    override fun get(environment: DataFetchingEnvironment): Any? {
        val arguments = withoutNullDefaults(environment.arguments, function.valueParameters)
        return super.get(DataFetchingEnvironmentImpl.newDataFetchingEnvironment(environment).arguments(arguments).build())
    }

    /** Kotlin で null を入れられず、初期値を持つものだけを除く。null を入れられるものは、null のまま渡す */
    private fun withoutNullDefaults(values: Map<*, *>, parameters: List<KParameter>): Map<String, Any?> {
        val byName = parameters.associateBy { it.name }
        return buildMap {
            for ((name, value) in values) {
                val parameter = byName[name]
                if (value == null && parameter != null && parameter.isOptional && !parameter.type.isMarkedNullable) continue
                put(name as String, if (parameter == null) value else cleaned(value, parameter.type))
            }
        }
    }

    private fun cleaned(value: Any?, type: KType?): Any? = when (value) {
        is List<*> -> value.map { cleaned(it, type?.arguments?.firstOrNull()?.type) }
        is Map<*, *> -> (type?.classifier as? KClass<*>)?.primaryConstructor?.let { withoutNullDefaults(value, it.parameters) } ?: value
        else -> value
    }
}

private class LoginRequired(target: Any?, function: KFunction<*>) : Operation(target, function) {
    override fun get(environment: DataFetchingEnvironment): Any? {
        actor()
        return super.get(environment)
    }
}

private class KuraseconDataFetchers : SimpleKotlinDataFetcherFactoryProvider() {
    override fun functionDataFetcherFactory(target: Any?, kClass: KClass<*>, kFunction: KFunction<*>): DataFetcherFactory<Any?> {
        val isOperation = target is Query || target is Mutation
        if (!isOperation) return super.functionDataFetcherFactory(target, kClass, kFunction)
        return DataFetcherFactory { if (kFunction.hasAnnotation<PublicOperation>()) Operation(target, kFunction) else LoginRequired(target, kFunction) }
    }
}

/** 業務上の理由はそのまま返す。それ以外は中身を見せず、ログにも値を出さない（NFR-022） */
private class KuraseconExceptionHandler : DataFetcherExceptionHandler {
    override fun handleException(parameters: DataFetcherExceptionHandlerParameters): CompletableFuture<DataFetcherExceptionHandlerResult> {
        val business = generateSequence(parameters.exception) { it.cause }.take(10).firstNotNullOfOrNull(::toBusinessException)
        if (business == null) {
            log.error("想定外のエラー：{}", parameters.path, withoutMessage(parameters.exception))
        }
        val error = GraphqlErrorBuilder.newError()
            .message(business?.message ?: "システムの内部でエラーが起きました")
            .path(parameters.path)
            .location(parameters.sourceLocation)
            .extensions(
                buildMap {
                    put("code", business?.code?.name ?: "INTERNAL")
                    put("reasons", business?.reasons.orEmpty())
                    business?.rule?.let { put("rule", it) }
                },
            )
            .build()
        return CompletableFuture.completedFuture(DataFetcherExceptionHandlerResult.newResult(error).build())
    }

    /** SQL のエラー文には、入力された値が入ることがある */
    private fun withoutMessage(cause: Throwable): Throwable =
        RuntimeException(cause.javaClass.name).apply { stackTrace = cause.stackTrace }
}

fun Application.configureGraphQl() {
    install(GraphQL) { useOperationsOf(getKoin()) }
}

/** Koin に登録したすべての操作から、スキーマを作る。サーバーと、スキーマの書き出しの両方で使う */
internal fun GraphQLConfiguration.useOperationsOf(koin: Koin) {
    schema {
        packages = listOf("com.sunlightjetrans.kurasecon.medi")
        queries = koin.getAll<Query>()
        mutations = koin.getAll<Mutation>()
        hooks = KuraseconSchemaHooks()
    }
    engine {
        dataFetcherFactoryProvider = KuraseconDataFetchers()
        exceptionHandler = KuraseconExceptionHandler()
    }
}

private val json = jacksonMapperBuilder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build()

/** 認証情報。Bearer のトークンと、選んだ医療機関の番号 */
data class Credentials(val accessToken: String?, val medicalInstitutionId: Long?)

fun ApplicationCall.credentials() = Credentials(
    request.header(HttpHeaders.Authorization)?.removePrefix("Bearer ")?.takeIf { it.isNotBlank() },
    request.header("X-Medical-Institution-Id")?.toLongOrNull(),
)

/**
 * GraphQL の 1 リクエストを、一つのトランザクションで処理する。エラーが一つでもあれば、すべて取り消す。
 * ライブラリの標準の route は途中でトランザクションを開けないので、エンジンだけを使う。
 */
fun Route.graphQlRoute(application: Application) {
    val handler = GraphQLRequestHandler(application.plugin(GraphQL).engine, KotlinDataLoaderRegistryFactory())
    val authenticator = application.get<Authenticator>()
    val publicOperations = publicOperationsOf(application.getKoin())
    post("/graphql") {
        val request = runCatching { json.readValue(call.receiveText(), GraphQLRequest::class.java) }.getOrNull()
        val response: GraphQLResponse<*> = if (request == null) {
            GraphQLResponse<Any?>(errors = listOf(GraphQLServerError("リクエストの形が正しくありません")))
        } else {
            // 期限の切れたトークンが付いていても、ログインの更新とログアウトはできる（BR-274）
            val credentials = if (usesOnly(publicOperations, request)) Credentials(null, null) else call.credentials()
            withContext(Dispatchers.IO) { execute(handler, authenticator, credentials, call.request.header("X-Visitor-Id"), request) }
        }
        call.respondText(json.writeValueAsString(response), ContentType.Application.Json)
    }
}

private fun execute(
    handler: GraphQLRequestHandler,
    authenticator: Authenticator,
    credentials: Credentials,
    visitorId: String?,
    request: GraphQLRequest,
): GraphQLResponse<*> {
    val operation = operationNames(request)
    var actor: Actor? = null
    val response = try {
        requestTransaction({
            authenticator.authenticate(credentials.accessToken, credentials.medicalInstitutionId).also { actor = it }
        }, visitorId) {
            // graphql-java は呼び出したスレッドで動くので、同じトランザクションの中で処理される
            val result = runBlocking {
                handler.executeRequest(request, emptyMap<Any, Any>().toGraphQLContext()) as GraphQLResponse<*>
            }
            if (result.errors.isNullOrEmpty()) writeOperationLog(actor, operation, isSucceeded = true) else rollback()
            result
        }
    } catch (e: BusinessException) {
        GraphQLResponse<Any?>(
            errors = listOf(GraphQLServerError(e.message!!, extensions = mapOf("code" to e.code.name, "reasons" to e.reasons))),
        )
    }
    if (!response.errors.isNullOrEmpty()) {
        val failedActor = actor
        requestTransaction({ failedActor }) { writeOperationLog(failedActor, operation, isSucceeded = false) }
    }
    return response
}

private fun publicOperationsOf(koin: Koin): Set<String> =
    (koin.getAll<Query>() + koin.getAll<Mutation>()).flatMap { it::class.declaredMemberFunctions }.filter { it.hasAnnotation<PublicOperation>() }.map { it.name }.toSet()

/** 分からないときは false とし、認証情報を確かめる */
private fun usesOnly(operations: Set<String>, request: GraphQLRequest): Boolean = runCatching {
    val selections = Parser.parse(request.query).getDefinitionsOfType(OperationDefinition::class.java).flatMap { it.selectionSet.selections }
    selections.isNotEmpty() && selections.all { it is Field && it.name in operations }
}.getOrDefault(false)

private fun operationNames(request: GraphQLRequest): String = runCatching {
    Parser.parse(request.query).getDefinitionsOfType(OperationDefinition::class.java)
        .flatMap { it.selectionSet.selections }.filterIsInstance<Field>().joinToString(",") { it.name }
}.getOrDefault("（解析できない）")
