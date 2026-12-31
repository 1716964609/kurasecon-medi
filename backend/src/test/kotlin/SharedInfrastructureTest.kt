package com.sunlightjetrans.kurasecon.medi

import com.sunlightjetrans.kurasecon.medi.common.JobQueueTable
import com.sunlightjetrans.kurasecon.medi.common.OperationLogTable
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedIdentityProvider
import com.sunlightjetrans.kurasecon.medi.karte.WardTable
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

class SharedInfrastructureTest : KuraseconTest() {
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
    fun `共通 省ける項目に null を渡すと、省いたときと同じ初期値になる`() {
        val clinic = clinic()
        val category = clinic.admin.mutate("registerMeasurementCategory", "name" to "架空の評価表", "sortOrder" to 10, select = "id").recordId
        val input = mapOf("name" to "架空の項目", "inputType" to "数字", "options" to null, "normalRanges" to null, "isRequired" to null, "isVisibleByDefault" to null, "unit" to null)
        val item = clinic.admin.mutate("registerMeasurementItem", "measurementCategoryId" to category, "input" to input, select = "isRequired isVisibleByDefault unit")
        assertEquals(listOf<String?>("false", "true", null), listOf("isRequired", "isVisibleByDefault", "unit").map(item::text))
        assertEquals(0, clinic.admin.query("departments", "includesAll" to null, select = "id").size(), "操作の引数も同じ")
    }

    @Test
    fun `共通 入れ子の入力と配列の中の入力でも、省ける項目の null は初期値になる`() {
        val clinic = clinic()
        val diseases = listOf(mapOf("code" to "8000001", "name" to "架空の病気", "isSpecificDisease" to null))
        clinic.admin.mutate("importNationalMasters", "files" to mapOf("name" to "架空", "effectiveFrom" to "2026-06-01", "diseases" to diseases, "abolishedCodes" to null), select = "id")
        assertEquals("false", clinic.admin.query("searchDiseases", "keyword" to "架空", select = "isSpecificDisease")[0].text("isSpecificDisease"))
        assertEquals("SCHEMA", clinic.admin.refused("registerWard", "input" to ward + ("name" to null), select = "id").code, "省けない項目の null は、これまでどおり断る")
    }

    @Test
    fun `共通 ログインしていなくても使える操作でも、省ける項目の null は初期値になる`() {
        val input = institutionInput("9900001", "架空病院") + mapOf("isRefillEnabled" to null, "outpatientDocuments" to null)
        val administrator = mapOf("name" to "架空 管理者", "email" to "admin@null.example", "role" to "職員", "occupation" to "医療事務")
        guest.mutate("setUpMedicalInstitution", "setupKey" to TestApp.SETUP_KEY, "medicalInstitution" to input, "administrator" to administrator, select = "id")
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
