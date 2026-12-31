package com.sunlightjetrans.kurasecon.medi

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.encoder.PatternLayoutEncoder
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.LoggingEvent
import ch.qos.logback.core.ConsoleAppender
import kotlin.test.Test
import kotlin.test.assertEquals
import org.slf4j.LoggerFactory
import org.slf4j.MDC

class LogFormatTest {
    private fun line(): String {
        val root = (LoggerFactory.getILoggerFactory() as LoggerContext).getLogger(Logger.ROOT_LOGGER_NAME)
        val encoder = (root.getAppender("STDOUT") as ConsoleAppender<ILoggingEvent>).encoder as PatternLayoutEncoder
        val event = LoggingEvent("", root, Level.INFO, "架空の知らせ", null, null).apply { threadName = "main" }
        return encoder.layout.doLayout(event).trimEnd()
    }

    @Test
    fun `NFR-046 ログの行に trace_id を出し、ないときは何も出さない`() {
        assertEquals("[main] INFO  ROOT - 架空の知らせ", line())
        MDC.putCloseable("trace_id", "0af7651916cd43dd8448eb211c80319c").use {
            assertEquals("[main] INFO  ROOT trace_id=0af7651916cd43dd8448eb211c80319c - 架空の知らせ", line())
        }
    }
}
