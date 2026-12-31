package com.sunlightjetrans.kurasecon.medi

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import java.net.ServerSocket
import java.net.URI
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.measureTimedValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.postgresql.ds.PGSimpleDataSource

/** サーバーで動かすための準備（インフラ計画の 6.2、9 章） */
class ServerPreparationTest : KuraseconTest() {
    private val url = "jdbc:postgresql://localhost:5432/kurasecon_medi_test"
    private fun sql(text: String) = DriverManager.getConnection(url, "kurasecon_medi", "").use { it.createStatement().use { statement -> statement.execute(text) } }
    private fun lastVersion() = java.io.File("src/main/resources/db/migration").list()!!.maxOf { it.removePrefix("V").substringBefore("__").toInt() }.toString()

    @Test
    fun `NFR-045 環境変数がなければ、いままでの設定で動く。初期値のコロンも読める`() {
        val config = ApplicationConfig("application.yaml")
        fun value(name: String) = config.property(name).getString()
        val expected = mapOf(
            "KURASECON_HOST" to ("ktor.deployment.host" to "127.0.0.1"), "KURASECON_PORT" to ("ktor.deployment.port" to "8080"),
            "KURASECON_DATABASE_URL" to ("database.url" to "jdbc:postgresql://localhost:5432/kurasecon_medi"), "KURASECON_DATABASE_USER" to ("database.user" to "kurasecon_medi"),
            "KURASECON_DATABASE_PASSWORD" to ("database.password" to ""), "KURASECON_DATABASE_POOL" to ("database.poolSize" to "10"), "KURASECON_IDENTITY_FILE" to ("simulator.identityFile" to "local-data/identity.json"),
            "KURASECON_FILE_DIRECTORY" to ("simulator.fileDirectory" to "local-data/files"), "KURASECON_MAX_FILE_BYTES" to ("simulator.maxFileBytes" to "5368709120"), "KURASECON_RELEASE" to ("release" to "development"),
        ).filterKeys { System.getenv(it) == null }
        assertEquals(expected.values.toMap(), expected.values.associate { (name, _) -> name to value(name) })
        if (System.getenv("KURASECON_DATABASE_PASSWORD") == null) assertNull(DatabaseSettings(config).password)
    }

    @Test
    fun `NFR-045 準備完了を、ログインなしで、版とマイグレーションの番号と一緒に返す`(): Unit = runBlocking {
        clinic()
        val response = TestApp.client.get("/health/ready")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
        assertEquals("""{"status":"ready","release":"development","schemaVersion":"${lastVersion()}"}""", response.bodyAsText())
        assertEquals(HttpStatusCode.NotFound, TestApp.client.get("/").status)
    }

    /** データベースのある [url] だけを変えて、準備完了を聞く */
    private fun unavailable(url: String) = testApplication {
        environment { config = MapApplicationConfig("database.url" to url, "database.user" to "kurasecon_medi", "release" to "abc123") }
        application { routing { healthRoute(this@application) } }
        startApplication()
        val (response, elapsed) = measureTimedValue { client.get("/health/ready") }
        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
        assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
        assertEquals("""{"status":"unavailable","release":"abc123"}""", response.bodyAsText())
        assertTrue(elapsed.inWholeMilliseconds < 2000, "$elapsed かかった")
    }

    @Test
    fun `NFR-045 データベースにつながらなければ、理由を出さずに 503 を返す`() = unavailable("jdbc:postgresql://127.0.0.1:1/kurasecon_medi_test")

    @Test
    fun `NFR-045 データベースが答えないときも、2 秒以内に 503 を返す`() = ServerSocket(0).use { silent -> unavailable("jdbc:postgresql://127.0.0.1:${silent.localPort}/kurasecon_medi_test") }

    @Test
    fun `NFR-045 終わるときは、受け付けた処理の答えを返してから止まる`(): Unit = runBlocking {
        val received = CompletableDeferred<Unit>()
        val server = embeddedServer(Netty, port = 0, host = "127.0.0.1") {
            configureShutdown()
            routing {
                get("/slow") {
                    received.complete(Unit)
                    delay(1000)
                    call.respondText("終わりました")
                }
            }
        }.start()
        val port = server.engine.resolvedConnectors().single().port
        val answer = async(Dispatchers.IO) { URI("http://127.0.0.1:$port/slow").toURL().readText() }
        received.await()
        launch(Dispatchers.IO) { server.stop(200, 5000) }
        assertEquals("終わりました", answer.await())
    }

    @Test
    fun `NFR-045 前の版に戻しても、知らない番号のマイグレーションがあるまま起動できる`(): Unit = runBlocking {
        clinic()
        sql("INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success) SELECT max(installed_rank) + 1, '9999', 'next release', 'SQL', 'V9999__next_release.sql', 1, 'test', 1, true FROM flyway_schema_history")
        try {
            migrate(PGSimpleDataSource().apply { setUrl(this@ServerPreparationTest.url); user = "kurasecon_medi" })
            assertTrue(TestApp.client.get("/health/ready").bodyAsText().contains(""""schemaVersion":"9999""""))
        } finally {
            sql("DELETE FROM flyway_schema_history WHERE version = '9999'")
        }
    }
}
