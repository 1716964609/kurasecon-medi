package com.sunlightjetrans.henrypoc

import com.sunlightjetrans.henrypoc.common.JobQueueTable
import com.sunlightjetrans.henrypoc.common.OperationLogTable
import com.sunlightjetrans.henrypoc.common.Topic
import com.sunlightjetrans.henrypoc.common.enqueue
import com.sunlightjetrans.henrypoc.common.institutionTransaction
import com.sunlightjetrans.henrypoc.karte.SimulatedIdentityProvider
import com.sunlightjetrans.henrypoc.karte.WardTable
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

class SharedInfrastructureTest : HenryTest() {
    private val ward = mapOf("name" to "3階", "wardType" to "一般", "isCommunityCare" to false)

    @Test
    fun `共通 ログインしていなければ、業務の操作はすべて断る`() {
        assertEquals("UNAUTHENTICATED", guest.refusedQuery("home", select = "staff { id }").code)
        assertEquals("UNAUTHENTICATED", guest.refused("endRoom", "roomId" to 1, "lastDay" to "2026-06-30", select = "id").code)
    }

    @Test
    fun `共通 1 リクエストの中で一つでも失敗すれば、すべて取り消す`() {
        val admin = clinic().admin
        val literal = TestApp.literal(ward)
        val token = guest.mutate(
            "login", "email" to admin.email, "password" to admin.password,
            "otp" to SimulatedIdentityProvider.currentOtp(admin.otpSecret), select = "accessToken",
        )["accessToken"].asString()
        TestApp.send("mutation { a: registerWard(input: $literal) { id } b: registerWard(input: $literal) { id } }", token, admin.institutionId)
        assertEquals(0, admin.query("hospitalSettings", select = "wards { ward { id } }")["wards"].size())
    }

    @Test
    fun `共通 医療機関の設定は接続プールに残らず、設定がなければ 1 件も見えない`() {
        val admin = clinic().admin
        admin.mutate("registerWard", "input" to ward, select = "id")
        repeat(20) { assertEquals(0, transaction { WardTable.selectAll().count() }) }
        assertEquals(1, institutionTransaction(admin.institutionId) { WardTable.selectAll().count() })
    }

    @Test
    fun `共通 成功した操作も断った操作も、だれが行ったかを操作ログに残す`() {
        val admin = clinic().admin
        admin.mutate("registerWard", "input" to ward, select = "id")
        admin.refused("registerWard", "input" to ward, select = "id")
        val logs = institutionTransaction(admin.institutionId) {
            OperationLogTable.selectAll().where { OperationLogTable.operation eq "registerWard" }
                .map { it[OperationLogTable.staffId] to it[OperationLogTable.isSucceeded] }.toSet()
        }
        assertEquals(setOf<Pair<Long?, Boolean>>(admin.staffId to true, admin.staffId to false), logs)
    }

    @Test
    fun `共通 キューの仕事は、入れた医療機関からだけ見え、処理すると終わる`() {
        val a = clinic().admin
        val b = clinic("別の架空病院").admin
        institutionTransaction(a.institutionId) { enqueue(Topic.診察終了, 1) }
        fun waiting(institutionId: Long) = institutionTransaction(institutionId) {
            JobQueueTable.selectAll().where { JobQueueTable.finishedAt.isNull() }.count()
        }
        assertEquals(listOf(1L, 0L), listOf(waiting(a.institutionId), waiting(b.institutionId)))
        drainQueue()
        assertEquals(0, waiting(a.institutionId))
    }
}
