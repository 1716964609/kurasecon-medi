package com.sunlightjetrans.kurasecon.medi

import com.sunlightjetrans.kurasecon.medi.common.fileRoutes
import com.sunlightjetrans.kurasecon.medi.common.graphQlRoute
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
