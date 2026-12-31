package com.sunlightjetrans.kurasecon.medi

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.*
import io.ktor.server.config.ApplicationConfig
import javax.sql.DataSource
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.jdbc.Database

/** データベースへのつなぎ方。パスワードは、空なら渡さない */
class DatabaseSettings(config: ApplicationConfig) {
    val url = config.property("database.url").getString()
    val user = config.property("database.user").getString()
    val password = config.propertyOrNull("database.password")?.getString()?.ifEmpty { null }
    val poolSize = config.propertyOrNull("database.poolSize")?.getString()?.toInt() ?: DEFAULT_POOL_SIZE

    private companion object {
        const val DEFAULT_POOL_SIZE = 10
    }
}

fun Application.configureDatabase() {
    val settings = DatabaseSettings(environment.config)
    val hikariConfig = HikariConfig()
    hikariConfig.jdbcUrl = settings.url
    hikariConfig.username = settings.user
    settings.password?.let { hikariConfig.password = it }
    hikariConfig.maximumPoolSize = settings.poolSize

    val dataSource = HikariDataSource(hikariConfig)
    migrate(dataSource)
    Database.connect(dataSource)
    monitor.subscribe(ApplicationStopped) { dataSource.close() }
    log.info("Database connected")
}

/** 前の版に戻したときのため、この版が知らない新しい番号が適用済みでも、そのまま起動する */
internal fun migrate(dataSource: DataSource) {
    Flyway.configure().dataSource(dataSource).ignoreMigrationPatterns("*:future").load().migrate()
}
