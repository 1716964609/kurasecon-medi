package com.sunlightjetrans.henrypoc

import org.flywaydb.core.Flyway
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.*
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

fun Application.configureDatabase() {
    val hikariConfig = HikariConfig()
    hikariConfig.jdbcUrl = environment.config.property("database.url").getString()
    hikariConfig.username = environment.config.property("database.user").getString()

    val dataSource = HikariDataSource(hikariConfig)
    Flyway.configure().dataSource(dataSource).load().migrate()
    Database.connect(dataSource)
    monitor.subscribe(ApplicationStopped) { dataSource.close() }

    val version = transaction {
        exec("SELECT version()") { rs ->
            rs.next()
            rs.getString(1)
        }
    }
    log.info("Database connected: $version")
}