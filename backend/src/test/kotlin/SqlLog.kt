package com.sunlightjetrans.kurasecon.medi

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.AppenderBase
import java.util.concurrent.CopyOnWriteArrayList
import org.slf4j.LoggerFactory

/** アプリが発行した SQL を覚える。[start] から [stop] までの間だけ */
class SqlLog {
    val statements = CopyOnWriteArrayList<String>()
    private val logger = LoggerFactory.getLogger("Exposed") as Logger
    private val appender = object : AppenderBase<ILoggingEvent>() {
        override fun append(event: ILoggingEvent) {
            statements += event.formattedMessage
        }
    }

    fun start() {
        appender.start()
        logger.addAppender(appender)
        logger.isAdditive = false
        logger.level = Level.DEBUG
    }

    fun stop() {
        logger.level = null
        logger.isAdditive = true
        logger.detachAppender(appender)
    }
}
