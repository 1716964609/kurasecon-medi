package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientFileTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.PlaceVersions
import com.sunlightjetrans.kurasecon.medi.karte.Room
import com.sunlightjetrans.kurasecon.medi.karte.RoomTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.karte.WardCatalog
import com.sunlightjetrans.kurasecon.medi.karte.period
import com.sunlightjetrans.kurasecon.medi.karte.placeId
import com.sunlightjetrans.kurasecon.medi.order.NonInsuredService
import com.sunlightjetrans.kurasecon.medi.order.NonInsuredServiceSelectiveKind
import com.sunlightjetrans.kurasecon.medi.order.NonInsuredServiceTable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull

data class UninsuredChargeInput(
    val nonInsuredServiceId: Long,
    @GraphQLDescription("差額ベッドのときの病室") val roomId: Long? = null,
)

@GraphQLDescription("BR-147：複数の費用を、一度に説明して同意を得られる")
data class UninsuredExplanationInput(
    val patientId: Long,
    @GraphQLDescription("入院中の費用のときに入れる。差額ベッドでは必要") val hospitalizationId: Long? = null,
    val charges: List<UninsuredChargeInput>,
    @GraphQLDescription("治療上、個室が必要か（BR-146）") val isMedicallyNecessary: Boolean = false,
    @GraphQLDescription("病棟管理の都合による入室か（BR-146）") val isForWardConvenience: Boolean = false,
)

@GraphQLDescription("一つの費用の、徴収できるかと、説明する内容")
data class UninsuredChargeCheck(
    val service: NonInsuredService,
    val room: Room?,
    @GraphQLDescription("税込の金額。差額ベッドは 1 日あたり") val amount: BigDecimal,
    val canCollect: Boolean,
    @GraphQLDescription("A1：徴収できない理由") val reasons: List<String>,
    @GraphQLDescription("説明する内容") val explanation: String,
)

enum class UninsuredConsentState { 説明済, 同意済, 同意しない, 無効 }

data class UninsuredConsentView(
    val consent: UninsuredConsent,
    val serviceName: String,
    val roomName: String?,
    val explainedByName: String,
    @GraphQLDescription("今日の状態。金額か内容が変わった同意は「無効」（A3）") val state: UninsuredConsentState,
)

object UninsuredConsents {
    private const val MAX_BEDS = 4
    private val MIN_AREA = BigDecimal("6.4")

    private fun amountOf(service: NonInsuredService, room: Room?): BigDecimal =
        if (room == null) service.priceWithTax else roomChargeWithTax(service, room.roomCharge ?: BigDecimal.ZERO)

    fun roomChargeWithTax(service: NonInsuredService, charge: BigDecimal): BigDecimal =
        (charge * BigDecimal(100 + service.taxRate)).divide(BigDecimal(100), 0, RoundingMode.HALF_UP).setScale(2)

    /** 手順 2 と A1 */
    fun check(input: UninsuredExplanationInput): List<UninsuredChargeCheck> {
        val today = AppClock.today()
        PatientTable.get(input.patientId)
        val stay = input.hospitalizationId?.let(HospitalizationTable::get)
        validate {
            check(input.charges.isNotEmpty()) { "費用を選んでください" }
            check(input.charges.distinct().size == input.charges.size) { "同じ費用を二度選んでいます" }
            check(stay == null || stay.patientId == input.patientId) { "この患者の入院ではありません" }
        }
        val services = NonInsuredServiceTable.getAll(input.charges.map { it.nonInsuredServiceId }.distinct()).associateBy { it.id }
        val rooms = RoomTable.getAll(input.charges.mapNotNull { it.roomId }.distinct()).associateBy { it.id }
        return input.charges.map { charge ->
            val service = services.getValue(charge.nonInsuredServiceId)
            val room = charge.roomId?.let(rooms::getValue)
            val reasons = buildList {
                if ((service.validFrom != null && today < service.validFrom) || (service.validTo != null && today > service.validTo)) add("今日は使えない費用です")
                if (!service.isPosted) add("院内に掲示していない費用です")
                if (room != null) {
                    if (service.selectiveKind != NonInsuredServiceSelectiveKind.選定療養) add("差額ベッドには、選定療養の費用を選んでください")
                    if (stay == null) add("差額ベッドは、入院を選んでください")
                    if (today !in room.period) add("今日は使えない病室です")
                    if (room.roomCharge == null || room.roomCharge.signum() == 0) add("差額が登録されていない病室です")
                    if (room.bedCount > MAX_BEDS) add("$MAX_BEDS 床を超える病室です")
                    if (room.areaPerBed == null) add("一人あたりの面積が登録されていない病室です")
                    else if (room.areaPerBed < MIN_AREA) add("一人あたりの面積が $MIN_AREA ㎡ 未満です")
                    if (input.isMedicallyNecessary) add("治療上、個室が必要です")
                    if (input.isForWardConvenience) add("病棟管理の都合による入室です")
                }
            }
            val amount = amountOf(service, room)
            UninsuredChargeCheck(service, room, amount, reasons.isEmpty(), reasons, explanation(service, room, amount))
        }
    }

    private fun explanation(service: NonInsuredService, room: Room?, amount: BigDecimal): String {
        val price = "${amount.setScale(0, RoundingMode.HALF_UP).toPlainString()} 円（税込）"
        val lines = if (room == null) listOf("費用：${service.name}", "金額：$price")
        else listOf("費用：${service.name}", "病室：${room.name}（${room.bedCount} 床、一人あたり ${room.areaPerBed?.toPlainString() ?: "－"} ㎡）", "金額：1 日あたり $price")
        return (lines + "公的な医療保険は使えず、全額が自己負担になります。同意するかどうかは自由に選べます。").joinToString("\n")
    }

    /** 手順 3：説明したことを記録する。同じ費用の前の同意は、新しい説明で置き換える */
    fun explain(input: UninsuredExplanationInput): List<UninsuredConsentView> {
        PatientTable.lock(input.patientId)
        val checks = check(input)
        validate {
            for (item in checks) item.reasons.forEach { add("「${item.service.name}」は徴収できません。$it", if (item.room != null) "BR-146" else null) }
        }
        val names = checks.map { it.service.name }.toSet()
        val previous = active(input.patientId)
        val sameName = NonInsuredServiceTable.listByIds(previous.map { it.nonInsuredServiceId }).filterValues { it.name in names }.keys
        val today = AppClock.today()
        // 差額ベッドは、一つの入院で一つの病室の同意だけを使う。ほかの費用は、同じ名前のものを置き換える
        previous.filter { it.nonInsuredServiceId in sameName && (it.hospitalizationId == input.hospitalizationId || it.hospitalizationId == null) }
            .forEach { UninsuredConsentTable.overwrite(it.copy(revokedOn = today)) }
        return view(
            checks.map {
                UninsuredConsentTable.add(UninsuredConsent(0, input.patientId, it.service.id, input.hospitalizationId, it.room?.id, it.amount, AppClock.now(), actor().staffId))
            },
        )
    }

    private fun active(patientId: Long) = UninsuredConsentTable.list { (UninsuredConsentTable.patientId eq patientId) and UninsuredConsentTable.revokedOn.isNull() }

    private fun lockWaiting(ids: List<Long>): List<UninsuredConsent> {
        if (ids.isEmpty()) reject("説明した費用を選んでください")
        val consents = ids.distinct().sorted().map(UninsuredConsentTable::lock)
        validate {
            check(consents.distinctBy { it.patientId }.size == 1) { "一人の患者の費用だけを選んでください" }
            check(consents.all { stateOf(listOf(it), AppClock.today()).getValue(it.id) == UninsuredConsentState.説明済 }) { "説明した後、まだ返事を記録していない費用だけを選んでください。金額か内容が変わったときは、もう一度説明してください" }
        }
        return consents
    }

    /** 手順 4：署名した同意書と日付を保存する */
    fun agree(ids: List<Long>, patientFileId: Long, consentedOn: LocalDate): List<UninsuredConsentView> {
        val consents = lockWaiting(ids)
        val file = PatientFileTable.get(patientFileId)
        validate {
            check(file.patientId == consents.first().patientId) { "この患者のファイルを選んでください" }
            check(consentedOn <= AppClock.today()) { "同意日が、まだ来ていない日です" }
            check(consents.all { consentedOn >= it.explainedAt.toJstDate() }) { "同意日が、説明した日より前です" }
        }
        return view(consents.map { UninsuredConsentTable.save(it.copy(consentedOn = consentedOn, consentFileId = file.id)) })
    }

    /** A2 */
    fun decline(ids: List<Long>, reason: String): List<UninsuredConsentView> {
        if (reason.isBlank()) reject("徴収しない理由を入力してください")
        return view(lockWaiting(ids).map { UninsuredConsentTable.save(it.copy(notCollectedReason = reason.trim())) })
    }

    fun revoke(id: Long, revokedOn: LocalDate): UninsuredConsentView {
        val consent = UninsuredConsentTable.lock(id)
        if (consent.revokedOn != null) reject("この同意は、すでに取り消しています")
        if (revokedOn < consent.explainedAt.toJstDate() || revokedOn > AppClock.today()) reject("取消日は、説明した日から今日までの日にしてください")
        return view(listOf(UninsuredConsentTable.save(consent.copy(revokedOn = revokedOn)))).single()
    }

    fun of(patientId: Long): List<UninsuredConsentView> {
        PatientTable.get(patientId)
        return view(UninsuredConsentTable.list { UninsuredConsentTable.patientId eq patientId }.sortedByDescending { it.id })
    }

    private fun view(consents: List<UninsuredConsent>): List<UninsuredConsentView> {
        val services = NonInsuredServiceTable.listByIds(consents.map { it.nonInsuredServiceId })
        val rooms = RoomTable.listByIds(consents.mapNotNull { it.roomId })
        val staff = StaffTable.listByIds(consents.map { it.explainedBy })
        val states = stateOf(consents, AppClock.today())
        return consents.map { UninsuredConsentView(it, services.getValue(it.nonInsuredServiceId).name, it.roomId?.let(rooms::getValue)?.name, staff.getValue(it.explainedBy).name, states.getValue(it.id)) }
    }

    /** A3：費用または病室の、その日の金額か内容が説明したときと違えば、無効にする */
    private fun stateOf(consents: List<UninsuredConsent>, date: LocalDate): Map<Long, UninsuredConsentState> {
        val agreed = NonInsuredServiceTable.listByIds(consents.map { it.nonInsuredServiceId })
        val current = NonInsuredServiceTable.list { (NonInsuredServiceTable.name inList agreed.values.map { it.name }.distinct()) and isValidOn(NonInsuredServiceTable.validFrom, NonInsuredServiceTable.validTo, date) }.associateBy { it.name }
        val agreedRooms = RoomTable.listByIds(consents.mapNotNull { it.roomId })
        val currentRooms = PlaceVersions.of(emptyList(), agreedRooms.keys)
        return consents.associate { consent ->
            val before = agreed.getValue(consent.nonInsuredServiceId)
            val now = current[before.name]
            val oldRoom = consent.roomId?.let(agreedRooms::getValue)
            val newRoom = oldRoom?.let { currentRooms.roomOn(it.id, date) }?.takeIf { date in it.period }
            val isSame = now != null && now.category == before.category && now.selectiveKind == before.selectiveKind && (oldRoom == null || (newRoom != null && newRoom.bedCount == oldRoom.bedCount)) &&
                amountOf(now, newRoom).compareTo(consent.amount) == 0
            consent.id to when {
                consent.revokedOn != null && consent.revokedOn <= date -> UninsuredConsentState.無効
                consent.notCollectedReason != null -> UninsuredConsentState.同意しない
                !isSame -> UninsuredConsentState.無効
                consent.consentedOn != null -> UninsuredConsentState.同意済
                else -> UninsuredConsentState.説明済
            }
        }
    }

    /** 手順 6：その日に会計に計上できる同意。同意日より前と、取り消した日からは計上できない */
    fun collectibleOn(patientId: Long, date: LocalDate): List<UninsuredConsent> {
        val consents = UninsuredConsentTable.list { UninsuredConsentTable.patientId eq patientId }.filter { it.consentedOn != null && it.consentedOn <= date }
        val states = stateOf(consents, date)
        return consents.filter { states.getValue(it.id) == UninsuredConsentState.同意済 }
    }

    /** その日に使える、差額ベッドの同意。病室は、版が変わっても同じ病室とみなす */
    fun forRoomOn(stay: Hospitalization, room: Room, date: LocalDate): UninsuredConsent? {
        val consents = collectibleOn(stay.patientId, date).filter { it.hospitalizationId == stay.id && it.roomId != null }
        val rooms = RoomTable.listByIds(consents.mapNotNull { it.roomId })
        return consents.lastOrNull { consent -> rooms.getValue(consent.roomId!!).placeId == room.placeId }
    }

    /** 手順 3：同意書。患者が署名する */
    fun form(ids: List<Long>): String {
        val consents = UninsuredConsentTable.getAll(ids.distinct())
        if (consents.distinctBy { it.patientId }.size != 1) reject("一人の患者の費用を選んでください")
        val services = NonInsuredServiceTable.listByIds(consents.map { it.nonInsuredServiceId })
        val rooms = RoomTable.listByIds(consents.mapNotNull { it.roomId })
        val patient = PatientTable.get(consents.first().patientId)
        val items = consents.mapIndexed { i, consent -> "${i + 1}. " + explanation(services.getValue(consent.nonInsuredServiceId), consent.roomId?.let(rooms::getValue), consent.amount).replace("\n", "\n   ") }
        val explainer = StaffTable.get(consents.first().explainedBy)
        return (
            listOf("保険外の費用についての同意書", "", "患者番号：${patient.patientNumber}", "患者氏名：${patient.name}", "") + items +
                listOf("", "説明した日時：${consents.first().explainedAt.atZoneSameInstant(JST).toLocalDateTime().withNano(0)}", "説明した人：${explainer.name}", "", "上の説明を受け、費用の負担に同意します。", "同意日：　　　　年　　月　　日", "署名：")
            ).joinToString("\n")
    }
}

class UninsuredConsentQuery : Query {
    @GraphQLDescription("UC-057 手順 2：患者から徴収できるかを検査し、説明する内容を返す")
    fun uninsuredChargeCheck(input: UninsuredExplanationInput): List<UninsuredChargeCheck> = UninsuredConsents.check(input)

    @GraphQLDescription("UC-057：患者の、保険外費用の説明と同意。新しい順")
    fun uninsuredConsents(patientId: Long): List<UninsuredConsentView> = UninsuredConsents.of(patientId)

    @GraphQLDescription("UC-057 手順 3：患者が署名する同意書の文面。複数の費用を一枚にできる（BR-147）")
    fun uninsuredConsentForm(ids: List<Long>): String = UninsuredConsents.form(ids)

    @GraphQLDescription("UC-057 手順 6：その日に会計に計上できる同意")
    fun collectibleConsents(patientId: Long, date: LocalDate): List<UninsuredConsent> {
        PatientTable.get(patientId)
        return UninsuredConsents.collectibleOn(patientId, date)
    }
}

class UninsuredConsentMutation : Mutation {
    @GraphQLDescription("UC-057 手順 3：患者に説明したことを記録する。同じ費用の前の同意は無効になる（A3）")
    fun explainUninsuredCharges(input: UninsuredExplanationInput): List<UninsuredConsentView> = UninsuredConsents.explain(input)

    @GraphQLDescription("UC-057 手順 4：署名した同意書（患者のファイル）と同意日を保存する。日付を省けば今日")
    fun recordUninsuredConsent(ids: List<Long>, patientFileId: Long, consentedOn: LocalDate? = null): List<UninsuredConsentView> = UninsuredConsents.agree(ids, patientFileId, consentedOn ?: AppClock.today())

    @GraphQLDescription("UC-057 A2：患者が同意しなかった")
    fun declineUninsuredConsent(ids: List<Long>, reason: String): List<UninsuredConsentView> = UninsuredConsents.decline(ids, reason)

    @GraphQLDescription("UC-057：同意を取り消す。取消日から計上できない")
    fun revokeUninsuredConsent(id: Long, revokedOn: LocalDate? = null): UninsuredConsentView = UninsuredConsents.revoke(id, revokedOn ?: AppClock.today())
}
