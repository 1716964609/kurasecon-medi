package com.sunlightjetrans.kurasecon.medi.demo

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import com.sunlightjetrans.kurasecon.medi.common.BusinessException
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.QueueWorker
import com.sunlightjetrans.kurasecon.medi.common.configureGraphQl
import com.sunlightjetrans.kurasecon.medi.configureDatabase
import com.sunlightjetrans.kurasecon.medi.configureKoin
import com.sunlightjetrans.kurasecon.medi.configureRouting
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedIdentityProvider
import com.sunlightjetrans.kurasecon.medi.karte.requireStrong
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.testing.TestApplication
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.system.exitProcess
import kotlinx.coroutines.runBlocking
import org.koin.core.Koin
import org.koin.ktor.ext.getKoin
import org.slf4j.LoggerFactory
import tools.jackson.module.kotlin.jacksonObjectMapper

private const val PASSWORD = "KURASECON_DEMO_PASSWORD"

/** true なら件数だけを出し、鍵もメールアドレスも出さない。サーバーのログに残さないためである */
private const val QUIET = "KURASECON_DEMO_QUIET"

private val isQuiet = System.getenv(QUIET) == "true"

/** 画面を試すための架空のデータを入れる。サーバーと同じアプリを、通信の口を開かずに動かす */
fun main() {
    if (isQuiet) (LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger).level = Level.ERROR
    val message = try {
        load()
    } catch (e: IllegalStateException) {
        System.err.println(e.message)
        exitProcess(1)
    }
    println(message)
}

private fun load(): String {
    val password = System.getenv(PASSWORD).orEmpty()
    check(password.isNotEmpty()) { "職員のパスワードを、環境変数 $PASSWORD で渡してください" }
    try {
        requireStrong(password)
    } catch (e: BusinessException) {
        error("$PASSWORD：${e.message}")
    }
    val settings = ApplicationConfig("application.yaml")
    fun setting(name: String) = settings.property(name).getString()
    // サーバーは起動したときに職員の情報を読むので、動いたままだと、新しい職員が消える
    check(!isListening(setting("ktor.deployment.host"), setting("ktor.deployment.port").toInt())) { "ポート ${setting("ktor.deployment.port")} でサーバーが動いています。止めてから、もう一度実行してください" }

    val setupKey = UUID.randomUUID().toString()
    val names = listOf("database.url", "database.user", "database.password", "database.poolSize", "release", "simulator.identityFile", "simulator.fileDirectory", "simulator.maxFileBytes")
    var started: Koin? = null
    val app = TestApplication {
        environment { config = MapApplicationConfig(names.map { it to setting(it) } + ("setup.key" to setupKey)) }
        application {
            configureKoin()
            configureDatabase()
            configureGraphQl()
            configureRouting()
            started = getKoin()
        }
    }
    val json = jacksonObjectMapper()
    val transport = Transport { document, variables, token, institutionId ->
        runBlocking {
            val response = app.client.post("/graphql") {
                token?.let { header("Authorization", "Bearer $it") }
                institutionId?.let { header("X-Medical-Institution-Id", "$it") }
                setBody(json.writeValueAsString(mapOf("query" to document, "variables" to variables)))
            }
            json.readTree(response.bodyAsText())
        }
    }
    try {
        runBlocking { app.start() }
        val koin = started!!
        val demo = DemoData(transport, koin.get<SimulatedIdentityProvider>(), setupKey, password, koin.get<FileStorage>()) { koin.get<QueueWorker>().drain() }
        val identityFile = Path.of(setting("simulator.identityFile"))
        if (demo.hasData()) return "すでにデータがあるので、何もしませんでした"
        // データベースだけを作り直したとき。前の職員の情報が残っていると、招待しても鍵を作れない
        check(!Files.exists(identityFile)) { "データベースは空ですが、前の職員の情報（${identityFile.toAbsolutePath()}）が残っています。別の場所に移してから、もう一度実行してください" }
        try {
            demo.load()
        } catch (e: IllegalStateException) {
            error("途中で止まりました。${e.message}\nここまでのデータは残っています\n${if (isQuiet) count(demo.accounts) else describe(demo.accounts)}")
        }
        if (isQuiet) return "架空のデータを入れました。${count(demo.accounts)}"
        return "架空のデータを入れました。パスワードは、すべて $PASSWORD の値です\n${describe(demo.accounts)}\n" +
            "認証アプリには、鍵を「時間ベース、6 桁、30 秒」で登録してください。鍵は、いましか表示しません"
    } finally {
        runBlocking { app.stop() }
    }
}

/** すべてのアドレスで待ち受ける設定なら、この機械のアドレスで確かめる */
private fun isListening(host: String, port: Int): Boolean {
    val target = if (host in setOf("0.0.0.0", "::")) "localhost" else host
    return runCatching { Socket().use { it.connect(InetSocketAddress(target, port), 500) } }.isSuccess
}

private fun count(accounts: List<DemoAccount>) = "医療機関 ${accounts.map { it.institution }.distinct().size} 件、職員 ${accounts.size} 件"

private fun describe(accounts: List<DemoAccount>): String = accounts.groupBy { it.institution }.entries.joinToString("\n") { (institution, staff) ->
    "\n$institution\n" + staff.joinToString("\n") { "  ${it.email}\t${it.otpKey}\t${it.occupation}\t${it.name}" }
}
