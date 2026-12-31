package com.sunlightjetrans.kurasecon.medi.common

import com.expediagroup.graphql.generator.hooks.SchemaGeneratorHooks
import graphql.GraphQLContext
import graphql.execution.CoercedVariables
import graphql.language.IntValue
import graphql.language.StringValue
import graphql.language.Value
import graphql.schema.Coercing
import graphql.schema.CoercingParseLiteralException
import graphql.schema.CoercingParseValueException
import graphql.schema.GraphQLFieldDefinition
import graphql.schema.GraphQLInputObjectType
import graphql.schema.GraphQLInputType
import graphql.schema.GraphQLNonNull
import graphql.schema.GraphQLScalarType
import graphql.schema.GraphQLType
import graphql.schema.GraphQLTypeUtil
import java.math.BigDecimal
import java.math.BigInteger
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.KType
import kotlin.reflect.full.primaryConstructor

private fun <T : Any> scalar(name: String, description: String, toOutput: (Any) -> Any, parse: (Any) -> T): GraphQLScalarType {
    val coercing = object : Coercing<T, Any> {
        override fun serialize(value: Any, context: GraphQLContext, locale: Locale): Any = toOutput(value)

        override fun parseValue(input: Any, context: GraphQLContext, locale: Locale): T =
            runCatching { parse(input) }.getOrElse { throw CoercingParseValueException("$name の値が正しくありません") }

        override fun parseLiteral(input: Value<*>, variables: CoercedVariables, context: GraphQLContext, locale: Locale): T {
            val raw: Any? = (input as? StringValue)?.value ?: (input as? IntValue)?.value
            return runCatching { parse(raw!!) }.getOrElse { throw CoercingParseLiteralException("$name の値が正しくありません") }
        }
    }
    return GraphQLScalarType.newScalar().name(name).description(description).coercing(coercing).build()
}

private val longScalar = scalar("Long", "64 ビットの整数", { it }) {
    when (it) {
        is Int, is Long -> (it as Number).toLong()
        is BigInteger -> it.longValueExact()
        else -> it.toString().toLong()
    }
}

/** 浮動小数点数は誤差が出るので受け取らない（NFR-025） */
private val decimalScalar = scalar("Decimal", "小数。誤差を避けるため文字列で表す（例：\"12.5\"）", { (it as BigDecimal).toPlainString() }) {
    require(it !is Double && it !is Float)
    BigDecimal(it.toString())
}
private val dateScalar = scalar("Date", "日付（例：2026-06-01）", { it.toString() }) { LocalDate.parse(it as String) }
private val dateTimeScalar = scalar("DateTime", "日時。日本時間で返す（例：2026-06-01T09:00+09:00）", { (it as OffsetDateTime).atZoneSameInstant(JST).toOffsetDateTime().toString() }) {
    OffsetDateTime.parse(it as String)
}

/** 状態や区分は業務の言葉（日本語）で受け渡す。GraphQL の enum は日本語を使えないので、値を限ったスカラーにする */
private fun enumScalar(type: KClass<*>): GraphQLScalarType {
    val values = type.java.enumConstants.associateBy { (it as Enum<*>).name }
    return scalar(type.simpleName!!, "次のどれか：${values.keys.joinToString("、")}", { (it as Enum<*>).name }) {
        requireNotNull(values[it as String])
    }
}

class KuraseconSchemaHooks : SchemaGeneratorHooks {
    private val enums = ConcurrentHashMap<KClass<*>, GraphQLScalarType>()
    private val inputs = ConcurrentHashMap<String, GraphQLInputObjectType>()

    /** Kotlin で既定値を付けた入力は、GraphQL でも省略できるようにする */
    override fun didGenerateGraphQLType(type: KType, generatedType: GraphQLType): GraphQLType {
        val input = GraphQLTypeUtil.unwrapNonNull(generatedType) as? GraphQLInputObjectType ?: return generatedType
        val relaxed = inputs.computeIfAbsent(input.name) {
            val optional = (type.classifier as KClass<*>).primaryConstructor.optionalNames()
            input.transform { builder ->
                builder.replaceFields(
                    input.fields.map { field ->
                        if (field.name in optional) field.transform { it.type(nullable(field.type)) } else field
                    },
                )
            }
        }
        return if (generatedType is GraphQLNonNull) GraphQLNonNull.nonNull(relaxed) else relaxed
    }

    override fun didGenerateQueryField(kClass: KClass<*>, function: KFunction<*>, fieldDefinition: GraphQLFieldDefinition) =
        withOptionalArguments(function, fieldDefinition)

    override fun didGenerateMutationField(kClass: KClass<*>, function: KFunction<*>, fieldDefinition: GraphQLFieldDefinition) =
        withOptionalArguments(function, fieldDefinition)

    private fun withOptionalArguments(function: KFunction<*>, field: GraphQLFieldDefinition): GraphQLFieldDefinition {
        val optional = function.optionalNames()
        return field.transform { builder ->
            builder.replaceArguments(
                field.arguments.map { argument ->
                    if (argument.name in optional) argument.transform { it.type(nullable(argument.type)) } else argument
                },
            )
        }
    }

    private fun KFunction<*>?.optionalNames() = this?.parameters.orEmpty().filter { it.isOptional }.map { it.name }.toSet()

    private fun nullable(type: GraphQLInputType): GraphQLInputType = GraphQLTypeUtil.unwrapNonNull(type) as GraphQLInputType

    override fun willGenerateGraphQLType(type: KType): GraphQLType? {
        val classifier = type.classifier as? KClass<*> ?: return null
        return when {
            classifier == Long::class -> longScalar
            classifier == BigDecimal::class -> decimalScalar
            classifier == LocalDate::class -> dateScalar
            classifier == OffsetDateTime::class -> dateTimeScalar
            classifier.java.isEnum -> enums.computeIfAbsent(classifier, ::enumScalar)
            else -> null
        }
    }
}
