package com.sunlightjetrans.kurasecon.medi

import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlin.test.*
import kotlinx.coroutines.runBlocking

class ServerTest {

    @Test
    fun `test readiness endpoint`() = runBlocking {
        assertEquals(HttpStatusCode.OK, TestApp.client.get("/health/ready").status)
    }

}
