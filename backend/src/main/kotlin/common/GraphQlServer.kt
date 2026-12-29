package com.sunlightjetrans.henrypoc.common

import com.expediagroup.graphql.dataloader.KotlinDataLoaderRegistryFactory
import com.expediagroup.graphql.generator.execution.FunctionDataFetcher
import com.expediagroup.graphql.generator.execution.SimpleKotlinDataFetcherFactoryProvider
import com.expediagroup.graphql.generator.extensions.toGraphQLContext
import com.expediagroup.graphql.server.execution.GraphQLRequestHandler
import com.expediagroup.graphql.server.ktor.GraphQL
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
import java.sql.SQLException
import java.util.concurrent.CompletableFuture
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.full.hasAnnotation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import io.ktor.http.ContentType
import org.koin.ktor.ext.get
import org.koin.ktor.ext.getKoin
import org.slf4j.LoggerFactory
import tools.jackson.databind.DeserializationFeature
import tools.jackson.module.kotlin.jacksonMapperBuilder

private val log = LoggerFactory.getLogger("com.sunlightjetrans.henrypoc.graphql")

/** ログインしていなくても使える操作に付ける。付いていない操作は、必ずログインを求める */
@Target(AnnotationTarget.FUNCTION)
annotation class PublicOperation

private class LoginRequired(target: Any?, function: KFunction<*>) : FunctionDataFetcher(target, function) {
    override fun get(environment: DataFetchingEnvironment): Any? {
        actor()
        return super.get(environment)
    }
}

private class HenryDataFetchers : SimpleKotlinDataFetcherFactoryProvider() {
    override fun functionDataFetcherFactory(target: Any?, kClass: KClass<*>, kFunction: KFunction<*>): DataFetcherFactory<Any?> {
        val isOperation = target is Query || target is Mutation
        if (!isOperation || kFunction.hasAnnotation<PublicOperation>()) {
            return super.functionDataFetcherFactory(target, kClass, kFunction)
        }
        return DataFetcherFactory { LoginRequired(target, kFunction) }
    }
}

/** 業務上の理由はそのまま返す。それ以外は中身を見せず、ログにも値を出さない（NFR-022） */
private class HenryExceptionHandler : DataFetcherExceptionHandler {
    override fun handleException(parameters: DataFetcherExceptionHandlerParameters): CompletableFuture<DataFetcherExceptionHandlerResult> {
        val business = generateSequence(parameters.exception) { it.cause }.take(10).firstNotNullOfOrNull(::toBusiness)
        if (business == null) {
            log.error("想定外のエラー：{}", parameters.path, withoutMessage(parameters.exception))
        }
        val error = GraphqlErrorBuilder.newError()
            .message(business?.message ?: "システムの内部でエラーが起きた")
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

    private fun toBusiness(cause: Throwable): BusinessException? = when {
        cause is BusinessException -> cause
        cause is SQLException && cause.sqlState == "23505" ->
            BusinessException(ErrorCode.CONFLICT, listOf("同じ内容がすでに登録されている"))
        cause is SQLException && cause.sqlState == "23P01" ->
            BusinessException(ErrorCode.CONFLICT, listOf("期間がほかの登録と重なる"))
        cause is SQLException && cause.sqlState == "23503" ->
            BusinessException(ErrorCode.INVALID, listOf("指定した対象が見つからないか、ほかから使われている"))
        cause is SQLException && cause.sqlState in setOf("23514", "23502", "22001", "22003") ->
            BusinessException(ErrorCode.INVALID, listOf("入力した値が、決められた範囲または組合せに合わない"))
        else -> null
    }

    /** SQL のエラー文には、入力された値が入ることがある */
    private fun withoutMessage(cause: Throwable): Throwable =
        RuntimeException(cause.javaClass.name).apply { stackTrace = cause.stackTrace }
}

fun Application.configureGraphQl() {
    install(GraphQL) {
        schema {
            packages = listOf("com.sunlightjetrans.henrypoc")
            queries = getKoin().getAll<Query>()
            mutations = getKoin().getAll<Mutation>()
            hooks = HenrySchemaHooks()
        }
        engine {
            dataFetcherFactoryProvider = HenryDataFetchers()
            exceptionHandler = HenryExceptionHandler()
        }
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
    post("/graphql") {
        val request = runCatching { json.readValue(call.receiveText(), GraphQLRequest::class.java) }.getOrNull()
        val response: GraphQLResponse<*> = if (request == null) {
            GraphQLResponse<Any?>(errors = listOf(GraphQLServerError("リクエストの形が正しくない")))
        } else {
            val credentials = call.credentials()
            withContext(Dispatchers.IO) { execute(handler, authenticator, credentials, request) }
        }
        call.respondText(json.writeValueAsString(response), ContentType.Application.Json)
    }
}

private fun execute(
    handler: GraphQLRequestHandler,
    authenticator: Authenticator,
    credentials: Credentials,
    request: GraphQLRequest,
): GraphQLResponse<*> {
    val operation = operationNames(request)
    var actor: Actor? = null
    val response = try {
        requestTransaction({
            authenticator.authenticate(credentials.accessToken, credentials.medicalInstitutionId).also { actor = it }
        }) {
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

private fun operationNames(request: GraphQLRequest): String = runCatching {
    Parser.parse(request.query).getDefinitionsOfType(OperationDefinition::class.java)
        .flatMap { it.selectionSet.selections }.filterIsInstance<Field>().joinToString(",") { it.name }
}.getOrDefault("（解析できない）")
