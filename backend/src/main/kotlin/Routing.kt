package com.sunlightjetrans.kurasecon.medi

import com.sunlightjetrans.kurasecon.medi.common.fileRoutes
import com.sunlightjetrans.kurasecon.medi.common.graphQlRoute
import io.ktor.server.application.*
import io.ktor.server.routing.*

fun Application.configureRouting() {
    routing {
        healthRoute(this@configureRouting)
        graphQlRoute(this@configureRouting)
        fileRoutes(this@configureRouting)
    }
}
