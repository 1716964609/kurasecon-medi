package com.sunlightjetrans.kurasecon.medi

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import java.sql.DriverManager
import java.util.Properties
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import tools.jackson.module.kotlin.jacksonObjectMapper

/** 準備完了を答える。リリースのときに、版とマイグレーションの番号を確かめるために使う。ログインは要らない */
internal fun Route.healthRoute(app: Application) {
    val database = DatabaseSettings(app.environment.config)
    val release = app.environment.config.propertyOrNull("release")?.getString() ?: "development"
    get("/health/ready") {
        // データベースの答えを待つ処理は途中で止められないので、別に動かし、時間が来たら待つのをやめる
        val version = withTimeoutOrNull(ANSWER_WITHIN) { app.async(Dispatchers.IO) { runCatching { schemaVersion(database) }.getOrNull() }.await() }
        val body = if (version != null) mapOf("status" to "ready", "release" to release, "schemaVersion" to version) else mapOf("status" to "unavailable", "release" to release)
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respondText(JSON.writeValueAsString(body), ContentType.Application.Json, if (version != null) HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable)
    }
}

private val JSON = jacksonObjectMapper()

/** 2 秒以内に答えるため、残りを通信に使う */
private val ANSWER_WITHIN = 1800.milliseconds

/** 適用済みのマイグレーションの、最後の番号。接続プールが混んでいても答えられるように、毎回つなぐ */
private fun schemaVersion(database: DatabaseSettings): String? {
    val properties = Properties().apply {
        setProperty("user", database.user)
        database.password?.let { setProperty("password", it) }
        setProperty("connectTimeout", "2")
        setProperty("socketTimeout", "2")
    }
    return DriverManager.getConnection(database.url, properties).use { connection ->
        connection.createStatement().use { statement ->
            statement.executeQuery("SELECT version FROM flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank DESC LIMIT 1").use { if (it.next()) it.getString(1) else null }
        }
    }
}
