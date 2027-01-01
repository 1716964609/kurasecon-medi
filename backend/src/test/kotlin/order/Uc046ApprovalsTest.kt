package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.Clinic
import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.Masters.disease
import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class Uc046ApprovalsTest : KuraseconTest() {
    private inner class Scene(val clinic: Clinic, val doctor: User) {
        val clerk = clinic.staff(input = mapOf("name" to "架空 職員"))
        val patient = clinic.patient()
        val stay = clinic.admit(patient, doctor)

        fun order(user: User = clerk, stay: Long = this.stay, vararg more: Pair<String, Any?>): Long = user.mutate(
            "orderImaging", "header" to mapOf("hospitalizationId" to stay, "doctorId" to doctor.staffId) + more, "input" to clinic.imagingInput(), select = "order { id }",
        )["order"].recordId
        fun approve(vararg ids: Long, user: User = doctor) = user.mutate("approveOrders", "ids" to ids.toList(), select = "order { status }").rows.map { it["order"].text("status") }
        fun accept(vararg ids: Long, user: User = clerk) = user.mutate("acceptOrders", "ids" to ids.toList(), select = "order { status }").rows.map { it["order"].text("status") }
        fun requests(user: User = clerk, vararg filter: Pair<String, Any?>) = user.query("orderRequests", *filter, select = "request { order { id } }").rows.map { it["request"]["order"].recordId }
        fun status(id: Long) = clerk.query("order", "id" to id, select = "order { status }")["order"].text("status")
        fun history(id: Long) = clerk.query("orderHistory", "orderId" to id, select = "status changedBy changedAt reason").rows
    }

    private fun scene(): Scene = clinic().let {
        Masters.register(it.admin, "2026-06-01", "diseases" to listOf(disease("8000001")), "procedures" to listOf(procedure("140000001")))
        Scene(it, it.doctor(input = mapOf("name" to "架空 医師")))
    }

    @Test
    fun `UC-046 医師が承認すると「有効」になり、操作者と日時が残る`(): Unit = with(scene()) {
        val order = order()
        at("2026-06-15T11:30")
        assertEquals(listOf<String?>("有効"), approve(order))
        val history = history(order)
        assertEquals(listOf<String?>("未承認", "有効"), history.map { it.text("status") })
        assertEquals("架空 医師" to "2026-06-15T11:30+09:00", history.last().let { it.text("changedBy") to it.text("changedAt") })
        assertEquals(emptyList(), requests())
    }

    @Test
    fun `UC-046 依頼一覧を種類、状態、医師、病室で絞り込める`(): Unit = with(scene()) {
        val other = clinic.doctor()
        val ward = clinic.ward()
        val room = clinic.room(ward, "202")
        val stay = clinic.admit(clinic.patient(), other, more = arrayOf("roomId" to room))
        val (mine, theirs) = order() to clerk.mutate(
            "orderMeal", "header" to mapOf("hospitalizationId" to stay, "doctorId" to other.staffId), "input" to clinic.mealInput("startTiming" to "昼"), select = "order { id }",
        )["order"].recordId
        assertEquals(listOf(mine, theirs), requests())
        assertEquals(listOf(theirs), requests(filter = arrayOf("roomId" to room)))
        assertEquals(listOf(mine), requests(filter = arrayOf("doctorId" to doctor.staffId)))
        assertEquals(listOf(theirs), requests(filter = arrayOf("kinds" to listOf("食事"))))
        assertEquals(emptyList(), requests(filter = arrayOf("statuses" to listOf("未受諾"))))
    }

    @Test
    fun `UC-046 内容と一緒に、編集の前後の差分を示す`(): Unit = with(scene()) {
        val disease = doctor.mutate(
            "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "8000001", "startDate" to "2026-06-01", "scope" to "入院"), select = "disease { id }",
        )["disease"].recordId
        val input = mapOf("diseaseCategory" to "運動器", "patientDiseaseId" to disease, "startReason" to "手術日", "startDateForLimit" to "2026-06-15", "hasPt" to true)
        val order = doctor.mutate("orderRehabilitation", "header" to mapOf("hospitalizationId" to stay), "input" to input, select = "order { id }")["order"].recordId
        clerk.mutate("updateRehabilitation", "orderId" to order, "startDate" to "2026-06-15", "input" to input + ("hasOt" to true), select = "order { id }")
        val shown = doctor.query("orderRequests", select = "changes request { content { ... on RehabilitationContent { detail { hasOt } } } }")[0]
        assertEquals("内容：PT → PT、OT" to "true", shown.text("changes") to shown["request"]["content"]["detail"].text("hasOt"))
    }

    @Test
    fun `BR-113 職員が入力したものは担当医が承認し、医師が入力したものは職員が受諾する`(): Unit = with(scene()) {
        val (byClerk, byDoctor) = order() to order(doctor)
        for (user in listOf(clerk, clinic.doctor())) assertRule("BR-113", user.refused("approveOrders", "ids" to listOf(byClerk), select = "order { id }"))
        assertRule("BR-113", doctor.refused("acceptOrders", "ids" to listOf(byDoctor), select = "order { id }"))
        clerk.refused("acceptOrders", "ids" to listOf(byClerk), select = "order { id }")
        doctor.refused("approveOrders", "ids" to listOf(byDoctor), select = "order { id }")
        assertEquals(listOf<String?>("未承認", "未受諾"), listOf(byClerk, byDoctor).map(::status), "処理待ちのまま")
        assertEquals(listOf<String?>("有効", "有効"), approve(byClerk) + accept(byDoctor))
    }

    @Test
    fun `BR-113 担当医が退職した後は、別の医師が承認できる`(): Unit = with(scene()) {
        val order = order()
        val change = mapOf("name" to "架空 医師", "occupation" to "医師", "retiredOn" to "2026-06-20")
        clinic.admin.mutate("updateStaff", "staffId" to doctor.staffId, "input" to change, select = "id")
        val successor = clinic.doctor()
        at("2026-06-20T09:00")
        assertRule("BR-113", successor.refused("approveOrders", "ids" to listOf(order), select = "order { id }"))
        at("2026-06-21T09:00")
        assertEquals(listOf<String?>("有効"), approve(order, user = successor))
    }

    @Test
    fun `BR-275 UC-046 A1 確認の依頼の一覧だけで、患者、注意事項、依頼した職員、今の内容が分かる`(): Unit = with(scene()) {
        val shown = "id patient { id patientNumber name } alerts { allergyNames hasInfection } requestedByName currentContent diseaseName diseaseStartDate"
        fun requests(vararg more: Pair<String, Any?>) = doctor.query("confirmationRequests", *more, select = shown).rows
        clerk.mutate("registerPatientAllergy", "patientId" to patient, "input" to mapOf("category" to "薬剤", "name" to "架空の薬", "startedOn" to "2026-06-01"), select = "allergies { id }")
        val session = clinic.session(clinic.patient("架空 外来"), doctor)
        clerk.mutate("openOutpatientRecord", "sessionId" to session, select = "isEditable")
        for (content in listOf("架空の下書き", "架空の本文")) clerk.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to content), select = "id")
        val input = mapOf("diseaseCode" to "8000001", "startDate" to "2026-06-15", "scope" to "入院", "isSuspected" to true)
        clerk.mutate("registerPatientDisease", "patientId" to patient, "input" to input, "doctorId" to doctor.staffId, select = "disease { id }")

        val (record, disease) = requests()
        val clerkName = clerk.query("home", select = "staff { name }")["staff"].text("name")
        val expected = doctor.query("patientDiseases", "patientId" to patient, select = "disease { displayName }")[0]["disease"].text("displayName")
        assertEquals(listOf("架空　外来", clerkName, "架空の本文", null, null), listOf(record["patient"].text("name"), record.text("requestedByName"), record.text("currentContent"), record.text("diseaseName"), record.text("diseaseStartDate")))
        assertEquals(listOf(null, expected, "2026-06-15"), listOf("currentContent", "diseaseName", "diseaseStartDate").map(disease::text))
        assertEquals(patient, disease["patient"].recordId)
        assertEquals(listOf(emptyList(), listOf("架空の薬")), listOf(record, disease).map { it["alerts"]["allergyNames"].rows.map { name -> name.asString() } })
        assertEquals(0, clinic("別の架空病院").doctor().query("confirmationRequests", select = shown).size(), "ほかの医療機関の依頼は見えない")

        for (request in listOf(record, disease)) {
            val discarded = doctor.mutate("decideConfirmation", "id" to request.recordId, "isApproved" to false, select = "__typename status currentContent diseaseName")
            assertEquals(listOf("ConfirmationRequest", "破棄済", null, null), listOf("__typename", "status", "currentContent", "diseaseName").map(discarded::text))
        }
        assertEquals(2, requests("status" to "破棄済").size, "なくなった診療録と傷病名の依頼も、一覧に残る")
    }

    @Test
    fun `BR-275 UC-046 A1 確認の依頼に、職員が最後に変更した日時と、入外の範囲を示す`(): Unit = with(scene()) {
        val shown = "id editedAt scope"
        val session = clinic.session(clinic.patient(), doctor)
        clerk.mutate("openOutpatientRecord", "sessionId" to session, select = "isEditable")
        fun write(content: String) = clerk.mutate("saveOutpatientRecord", "sessionId" to session, "input" to mapOf("content" to content), select = "id")
        val input = mapOf("diseaseCode" to "8000001", "startDate" to "2026-06-15", "scope" to "入院・外来")
        at("2026-06-15T10:00")
        write("架空の下書き")
        val disease = clerk.mutate("registerPatientDisease", "patientId" to patient, "input" to input, "doctorId" to doctor.staffId, select = "disease { id }")["disease"].recordId
        fun seen() = doctor.query("confirmationRequests", select = shown).rows.map { it.text("scope") to it.text("editedAt") }
        assertEquals(listOf<Pair<String?, String?>>("外来" to "2026-06-15T10:00+09:00", "入院・外来" to "2026-06-15T10:00+09:00"), seen())

        at("2026-06-15T10:05")
        write("架空の本文")
        clerk.mutate("updatePatientDisease", "id" to disease, "input" to input + ("scope" to "入院"), "doctorId" to doctor.staffId, select = "disease { id }")
        assertEquals(listOf<Pair<String?, String?>>("外来" to "2026-06-15T10:05+09:00", "入院" to "2026-06-15T10:05+09:00"), seen(), "依頼は 1 件のまま、日時と範囲だけが新しくなる")

        val ids = doctor.query("confirmationRequests", select = "id").rows.map { it.recordId }
        at("2026-06-15T10:10")
        val decided = ids.map { doctor.mutate("decideConfirmation", "id" to it, "isApproved" to true, select = shown) }
        assertEquals(listOf<String?>("2026-06-15T10:05+09:00", "2026-06-15T10:05+09:00"), decided.map { it.text("editedAt") }, "承認しても、変更した日時は変わらない")
    }

    @Test
    fun `UC-046 A1 A2 オーダーと、職員が変更した傷病名を、まとめて承認する`(): Unit = with(scene()) {
        val orders = List(2) { order() }
        val input = mapOf("diseaseCode" to "8000001", "startDate" to "2026-06-15", "scope" to "入院")
        clerk.mutate("registerPatientDisease", "patientId" to patient, "input" to input, "doctorId" to doctor.staffId, select = "disease { id }")
        val confirmations = doctor.query("confirmationRequests", "doctorId" to doctor.staffId, select = "id").rows.map { it.recordId }
        val count = doctor.mutate("approveAll", "orderIds" to orders, "confirmationRequestIds" to confirmations, select = "orders confirmations")
        assertEquals("2" to "1", count.text("orders") to count.text("confirmations"))
        assertEquals(listOf<String?>("有効", "有効"), orders.map(::status))
        assertEquals(0, doctor.query("confirmationRequests", select = "id").size())
        assertEquals("承認済", doctor.query("patientDiseases", "patientId" to patient, select = "disease { status }")[0]["disease"].text("status"))
    }

    @Test
    fun `UC-046 A3 修正を頼むと、処理待ちのまま理由が残る`(): Unit = with(scene()) {
        val order = order()
        doctor.refused("requestOrderCorrection", "id" to order, "reason" to " ", select = "order { id }")
        doctor.mutate("requestOrderCorrection", "id" to order, "reason" to "部位が違います", select = "order { id }")
        assertEquals(listOf(order), requests())
        assertContains(history(order).last().text("reason")!!, "部位が違います")
    }

    @Test
    fun `UC-046 A4 実施日が決まっていなければ、承認しても「準備中」になる`(): Unit = with(scene()) {
        assertEquals(listOf<String?>("準備中"), approve(order(more = arrayOf("isDateUndecided" to true))))
    }

    @Test
    fun `BR-114 承認の履歴は、照射などでは見られ、リハビリ、食事、会計依頼では見られない`(): Unit = with(scene()) {
        val header = mapOf("hospitalizationId" to stay, "doctorId" to doctor.staffId)
        val meal = clerk.mutate("orderMeal", "header" to header, "input" to clinic.mealInput("startTiming" to "昼"), select = "order { id }")["order"].recordId
        val request = clerk.mutate("requestAccounting", "header" to header, "input" to mapOf("items" to listOf(mapOf("procedureCode" to "140000001"))), select = "order { id }")["order"].recordId
        val imaging = order()
        approve(meal, request, imaging)
        assertEquals(listOf(1, 1, 2), listOf(meal, request, imaging).map { history(it).size })
    }

    @Test
    fun `BR-115 取り消したオーダーは、承認して元に戻せない`(): Unit = with(scene()) {
        val disease = doctor.mutate(
            "registerPatientDisease", "patientId" to patient, "input" to mapOf("diseaseCode" to "8000001", "startDate" to "2026-06-01", "scope" to "入院"), select = "disease { id }",
        )["disease"].recordId
        val input = mapOf("diseaseCategory" to "運動器", "patientDiseaseId" to disease, "startReason" to "手術日", "startDateForLimit" to "2026-06-15", "hasPt" to true)
        val order = clerk.mutate("orderRehabilitation", "header" to mapOf("hospitalizationId" to stay, "doctorId" to doctor.staffId), "input" to input, select = "order { id }")["order"].recordId
        clerk.mutate("cancelRehabilitation", "orderId" to order, "reason" to "架空の理由", select = "order { id }")
        assertRule("BR-115", doctor.refused("approveOrders", "ids" to listOf(order), select = "order { id }"))
        assertRule("BR-115", clerk.refused("acceptOrders", "ids" to listOf(order), select = "order { id }"))
    }

    @Test
    fun `BR-116 依頼一覧を開くと、「未承認」と「取消未承認」だけが示される`(): Unit = with(scene()) {
        val (byClerk, byDoctor) = order() to order(doctor)
        assertEquals(listOf(byClerk), requests())
        assertEquals(listOf(byDoctor), requests(filter = arrayOf("statuses" to listOf("未受諾"))))
    }

    @Test
    fun `UC-046 ほかの医療機関の依頼は見えず、承認も受諾もできない`(): Unit = with(scene()) {
        val order = order()
        val other = clinic("別の架空病院")
        val stranger = other.doctor()
        assertEquals(emptyList(), requests(stranger))
        assertEquals("NOT_FOUND", stranger.refused("approveOrders", "ids" to listOf(order), select = "order { id }").code)
        assertEquals("NOT_FOUND", other.staff().refused("acceptOrders", "ids" to listOf(order), select = "order { id }").code)
        assertEquals("NOT_FOUND", stranger.refused("requestOrderCorrection", "id" to order, "reason" to "架空", select = "order { id }").code)
    }
}
