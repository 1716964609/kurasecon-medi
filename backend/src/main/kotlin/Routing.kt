package com.sunlightjetrans.henrypoc

import com.sunlightjetrans.henrypoc.common.fileRoutes
import com.sunlightjetrans.henrypoc.common.graphQlRoute
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Application.configureRouting() {
    routing {
        get("/") {
            call.respondText("Hello, World!")
        }
        graphQlRoute(this@configureRouting)
        fileRoutes(this@configureRouting)
    }
}
