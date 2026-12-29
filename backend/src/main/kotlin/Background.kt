package com.sunlightjetrans.henrypoc

import com.sunlightjetrans.henrypoc.common.QueueWorker
import io.ktor.server.application.*
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.ktor.ext.inject

/** 起動している間、キューの仕事を続けて処理する。テストでは読み込まず、テストが処理の時点を決める */
fun Application.configureBackground() {
    val worker by inject<QueueWorker>()
    launch(Dispatchers.IO) {
        while (isActive) {
            try {
                worker.drain()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // データベースに一時的につながらないときも、止まらずに次の回で続ける
                log.error("キューの処理に失敗した：種類={}", e.javaClass.simpleName)
            }
            delay(1.seconds)
        }
    }
}
