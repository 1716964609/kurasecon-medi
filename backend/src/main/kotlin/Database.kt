package com.sunlightjetrans.kurasecon.medi

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.*
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.jdbc.Database

fun Application.configureDatabase() {
    val hikariConfig = HikariConfig()
    hikariConfig.jdbcUrl = environment.config.property("database.url").getString()
    hikariConfig.username = environment.config.property("database.user").getString()

    val dataSource = HikariDataSource(hikariConfig)
    Flyway.configure().dataSource(dataSource).load().migrate()
    Database.connect(dataSource)
    monitor.subscribe(ApplicationStopped) { dataSource.close() }
    log.info("Database connected")
}
