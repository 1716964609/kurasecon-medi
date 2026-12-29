package com.sunlightjetrans.henrypoc.common

import com.expediagroup.graphql.generator.hooks.SchemaGeneratorHooks
import graphql.GraphQLContext
import graphql.execution.CoercedVariables
import graphql.language.IntValue
import graphql.language.StringValue
import graphql.language.Value
import graphql.schema.Coercing
import graphql.schema.CoercingParseLiteralException
import graphql.schema.CoercingParseValueException
import graphql.schema.GraphQLScalarType
import graphql.schema.GraphQLType
import java.math.BigDecimal
import java.math.BigInteger
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass
import kotlin.reflect.KType

private fun <T : Any> scalar(name: String, description: String, toOutput: (Any) -> Any, parse: (Any) -> T): GraphQLScalarType {
    val coercing = object : Coercing<T, Any> {
        override fun serialize(value: Any, context: GraphQLContext, locale: Locale): Any = toOutput(value)

        override fun parseValue(input: Any, context: GraphQLContext, locale: Locale): T =
            runCatching { parse(input) }.getOrElse { throw CoercingParseValueException("$name の値が正しくない") }

        override fun parseLiteral(input: Value<*>, variables: CoercedVariables, context: GraphQLContext, locale: Locale): T {
            val raw: Any? = (input as? StringValue)?.value ?: (input as? IntValue)?.value
            return runCatching { parse(raw!!) }.getOrElse { throw CoercingParseLiteralException("$name の値が正しくない") }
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
private val dateTimeScalar = scalar("DateTime", "日時（例：2026-06-01T09:00:00+09:00）", { it.toString() }) {
    OffsetDateTime.parse(it as String)
}

/** 状態や区分は業務の言葉（日本語）で受け渡す。GraphQL の enum は日本語を使えないので、値を限ったスカラーにする */
private fun enumScalar(type: KClass<*>): GraphQLScalarType {
    val values = type.java.enumConstants.associateBy { (it as Enum<*>).name }
    return scalar(type.simpleName!!, "次のどれか：${values.keys.joinToString("、")}", { (it as Enum<*>).name }) {
        requireNotNull(values[it as String])
    }
}

class HenrySchemaHooks : SchemaGeneratorHooks {
    private val enums = ConcurrentHashMap<KClass<*>, GraphQLScalarType>()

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
