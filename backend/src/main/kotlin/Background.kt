package com.sunlightjetrans.kurasecon.medi

import com.sunlightjetrans.kurasecon.medi.common.QueueWorker
import com.sunlightjetrans.kurasecon.medi.common.Scheduler
import io.ktor.server.application.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.ktor.ext.inject

/** 起動している間、決まった日時の仕事をキューに入れ、キューの仕事を続けて処理する。テストでは読み込まず、テストが処理の時点を決める */
fun Application.configureBackground() {
    val worker by inject<QueueWorker>()
    val scheduler by inject<Scheduler>()
    repeatEvery(1.minutes, "決まった日時の仕事") { scheduler.run() }
    repeatEvery(1.seconds, "キューの処理") { worker.drain() }
}

private fun Application.repeatEvery(interval: Duration, name: String, action: () -> Unit) = launch(Dispatchers.IO) {
    while (isActive) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // データベースに一時的につながらないときも、止まらずに次の回で続ける
            log.error("{}に失敗した：種類={}", name, e.javaClass.simpleName)
        }
        delay(interval)
    }
}
