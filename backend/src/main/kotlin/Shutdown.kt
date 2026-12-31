package com.sunlightjetrans.kurasecon.medi

import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.ApplicationStopPreparing
import io.ktor.server.application.log
import java.util.concurrent.atomic.AtomicInteger

/**
 * 終わるときに、受け付けた処理が終わるのを待つ。待つのは shutdownTimeout まで。
 * Netty は、終わり始めるとすぐに接続を切るので、shutdownGracePeriod だけでは処理中の利用者に答えが届かない
 */
fun Application.configureShutdown() {
    val running = AtomicInteger()
    val timeout = environment.config.propertyOrNull("ktor.deployment.shutdownTimeout")?.getString()?.toLong() ?: DEFAULT_TIMEOUT
    intercept(ApplicationCallPipeline.Setup) {
        running.incrementAndGet()
        try {
            proceed()
        } finally {
            running.decrementAndGet()
        }
    }
    monitor.subscribe(ApplicationStopPreparing) {
        if (running.get() == 0) return@subscribe
        val until = System.nanoTime() + timeout * NANOS
        while (running.get() > 0 && System.nanoTime() < until) Thread.sleep(INTERVAL)
        if (running.get() > 0) log.warn("終わっていない処理が {} 件あるまま止まる", running.get()) else Thread.sleep(SENDING)
    }
}

private const val DEFAULT_TIMEOUT = 5000L
private const val NANOS = 1_000_000L
private const val INTERVAL = 20L

/** 最後の答えを送り終えるまでの余裕 */
private const val SENDING = 100L
