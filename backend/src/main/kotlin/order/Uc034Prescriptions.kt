package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalizations
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientHealthInsuranceRelationship
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import java.math.BigDecimal
import java.time.LocalDate

data class PrescriptionRpInput(
    @GraphQLDescription("剤形。一つの Rp の薬は、すべてこの剤形にする（BR-077）") val dosageForm: OrderRpDosageForm,
    val dosageUsageId: Long? = null,
    @GraphQLDescription("用法の補足、または自由記載の投与方法") val usageNote: String? = null,
    @GraphQLDescription("頓用。用法を選んだときは、用法の設定に従う") val isAsNeeded: Boolean = false,
    @GraphQLDescription("日数。頓用でない内用薬に必要") val days: Int? = null,
    @GraphQLDescription("回数。頓用の内用薬に必要") val repeatCount: Int? = null,
    @GraphQLDescription("隔日投与のとき、間に空ける日数") val intervalDays: Int? = null,
    @GraphQLDescription("多剤投与に数えないか（14 日以内の臨時の投薬）") val isExcludedFromPolypharmacy: Boolean = false,
    val dispensingInstruction: OrderRpDispensingInstruction? = null,
    @GraphQLDescription("外用薬の部位") val bodySite: String? = null,
    @GraphQLDescription("貼付剤の枚数または日数が、上限を超える理由（BR-086）") val excessReason: String? = null,
    val timings: List<RpTimingInput> = emptyList(),
    val items: List<RpItemInput>,
)

data class PrescriptionInput(
    @GraphQLDescription("院内か院外か") val dispensing: OrderRpDispensing,
    @GraphQLDescription("区分。省けば、外来は「外来」、入院は締切の設定から決める（BR-082）") val prescriptionType: OrderRpPrescriptionType? = null,
    @GraphQLDescription("リフィルで使える回数（1～3）。病院が有効にしたときだけ選べる（BR-084）") val refillCount: Int? = null,
    val rps: List<PrescriptionRpInput>,
) : OrderInput {
    /** 薬品と、Rp ごとに頓用かどうか */
    private class Content(val items: Map<RpItemInput, OrderedItem>, val asNeeded: List<Boolean>)

    override fun checkContent(date: LocalDate, problems: Problems) {
        content(date, problems)
    }

    private fun content(date: LocalDate, problems: Problems): Content {
        val items = OrderRps.resolve(problems, rps.flatMap { it.items }, date)
        val usages = DosageUsageTable.listByIds(rps.mapNotNull { it.dosageUsageId })
        problems.check(rps.isNotEmpty(), "BR-078") { "Rp を一つ以上入力してください" }
        problems.check(rps.size <= 99) { "Rp は 99 までです" }
        val asNeeded = rps.map { rp -> rp.dosageUsageId?.let(usages::get)?.isAsNeeded ?: rp.isAsNeeded }
        rps.forEachIndexed { i, rp -> checkRp(problems, "Rp ${i + 1}", rp, usages[rp.dosageUsageId], asNeeded[i], rp.items.mapNotNull(items::get), date) }
        checkPatches(problems, rps.flatMap { rp -> rp.items.mapNotNull(items::get).map { rp to it } })
        checkRefill(problems, items.values)
        return Content(items, asNeeded)
    }

    override fun plan(context: OrderContext, problems: Problems): OrderPlan {
        val content = content(context.masterDate, problems)
        val items = content.items
        val asNeeded = content.asNeeded
        OrderRps.checkNarcotics(problems, items.values, context)
        val judgements = judgeOtcSimilars(problems, context, items, asNeeded)
        val type = typeFor(problems, context)
        val endDate = context.date?.let { start -> rps.mapNotNull { rp -> rp.days?.takeIf { it > 0 }?.let { OrderRps.lastDay(start, it, rp.intervalDays) } }.maxOrNull() }
        return OrderPlan(OrderKind.処方, endDate, refillCount) { orderId ->
            rps.forEachIndexed { i, rp ->
                val record = OrderRp(
                    0, orderId, i + 1, type, dispensing, rp.dosageForm, asNeeded[i], rp.dosageUsageId, rp.usageNote?.ifBlank { null }, rp.isExcludedFromPolypharmacy, rp.days,
                    rp.intervalDays, rp.dispensingInstruction, rp.bodySite, null, rp.repeatCount, SELF_INJECTION.takeIf { rp.dosageForm == OrderRpDosageForm.注射 },
                    isSlidingScale = false, excessReason = rp.excessReason?.ifBlank { null },
                )
                val saved = OrderRps.store(record, rp.timings) { rpId -> rp.items.map { items.getValue(it).run { toRecord(rpId, substitutionOf(this)) } } }
                OtcSimilars.store(saved.id, judgements[i])
            }
        }
    }

    /** UC-034 A2、UC-035：対象薬の判断。入力がなければ、処方箋を発行するまでに入力する */
    private fun judgeOtcSimilars(problems: Problems, context: OrderContext, items: Map<RpItemInput, OrderedItem>, asNeeded: List<Boolean>): List<List<OtcSimilarJudgement?>> {
        val targets = OtcSimilars.targetsOn(items.values.mapNotNull { it.medicine?.code }, context.masterDate)
        val case = OtcSimilarCase(context.patient, context.scope == OrderScope.入院, context.masterDate)
        return rps.mapIndexed { i, rp ->
            rp.items.map { input ->
                val item = items[input] ?: return@map null
                val target = item.medicine?.let { targets[it.code] }
                if (target == null) {
                    problems.check(input.otcJudgement == null, "BR-092") { "${context.masterDate} の一部保険外療養の対象薬ではありません：${item.name}" }
                    return@map null
                }
                case.judge(problems, target, OtcUse(item.name, item.medicine.code, rp.dosageForm, asNeeded[i], rp.days), input.otcJudgement, context.doctor.id)
            }
        }
    }

    private fun checkRp(problems: Problems, label: String, rp: PrescriptionRpInput, usage: DosageUsage?, isAsNeeded: Boolean, items: List<OrderedItem>, date: LocalDate) = with(problems) {
        val medicines = items.filter { it.medicine != null }
        val isInternal = rp.dosageForm == OrderRpDosageForm.内用
        check(rp.items.any { it.equipmentCode == null }, "BR-078") { "$label：薬品を 1 種類以上入れてください。器材だけでは保存できません" }
        check(medicines.all { rp.dosageForm.name in it.facility!!.dosageForms.split("、") }, "BR-077") { "$label：剤形が${rp.dosageForm}ではない薬品が混ざっています" }
        check(rp.dosageUsageId != null || !rp.usageNote.isNullOrBlank(), "BR-078") { "$label：用法か、自由記載の投与方法を入力してください" }
        check(rp.dosageUsageId == null || (usage != null && (usage.validFrom == null || usage.validFrom <= date) && (usage.validTo == null || usage.validTo >= date))) { "$label：$date に使えない用法です" }
        check(!isInternal || isAsNeeded || rp.days != null, "BR-078") { "$label：日数を入力してください" }
        check(!isInternal || !isAsNeeded || rp.repeatCount != null, "BR-078") { "$label：頓用の回数を入力してください" }
        check(listOfNotNull(rp.days, rp.repeatCount).all { it in 1..999 } && (rp.intervalDays ?: 0) in 0..99) { "$label：日数または回数が正しくありません" }
        check(rp.dosageForm != OrderRpDosageForm.注射 || medicines.all { it.medicine!!.isSelfInjectable }) { "$label：処方できる注射薬は、在宅自己注射の対象の薬だけです" }
        val limit = medicines.mapNotNull { it.medicine!!.maxDays }.minOrNull()
        check(limit == null || (rp.days ?: 0) <= limit || !rp.excessReason.isNullOrBlank(), "BR-086") { "$label：日数の上限（$limit 日）を超える理由を入力してください" }
        OrderRps.checkTimings(this, rp.timings, 10)
        for (item in medicines) {
            val substitution = item.input.genericSubstitution
            check(substitution != OrderRpItemGenericSubstitution.変更不可 || item.input.noSubstitutionReason != null, "BR-086") { "「${item.name}」を変更不可にする理由を選んでください" }
            check(substitution != OrderRpItemGenericSubstitution.変更不可 || SELECTED !in item.name, "BR-083") { "「${item.name}」は患者希望の薬なので、変更不可にはできません" }
            check(substitution != OrderRpItemGenericSubstitution.変更不可 || GENERIC_NAME !in item.name, "BR-086") { "「${item.name}」は一般名の薬なので、変更不可にはできません" }
        }
    }

    /** BR-083：薬品自体に「（選）」が付いていれば、患者希望とみなす */
    private fun substitutionOf(item: OrderedItem) = if (SELECTED in item.name) OrderRpItemGenericSubstitution.患者希望 else item.input.genericSubstitution

    private fun checkPatches(problems: Problems, items: List<Pair<PrescriptionRpInput, OrderedItem>>) {
        val patches = items.filter { (rp, item) -> rp.dosageForm == OrderRpDosageForm.外用 && item.unit == "枚" }
        val total = patches.sumOf { (rp, item) -> item.input.dose * BigDecimal(rp.days ?: 1) }
        problems.check(total <= MAX_PATCHES || patches.any { !it.first.excessReason.isNullOrBlank() }, "BR-086") { "貼付剤が $MAX_PATCHES 枚を超える理由を入力してください" }
    }

    private fun checkRefill(problems: Problems, items: Collection<OrderedItem>) {
        if (refillCount == null) return
        problems.check(MedicalInstitutionTable.get(actor().medicalInstitutionId).isRefillEnabled, "BR-084") { "リフィルは、病院の設定で有効にすると使えます" }
        problems.check(refillCount in 1..3, "BR-084") { "リフィルで使えるのは最大 3 回までです" }
        problems.check(dispensing == OrderRpDispensing.院外, "BR-084") { "リフィルは、院外の処方箋だけで使えます" }
        items.filter { it.medicine?.isRefillable == false }.forEach { problems.add("「${it.name}」はリフィルにできません", "BR-084") }
    }

    private fun typeFor(problems: Problems, context: OrderContext): OrderRpPrescriptionType {
        val hospitalization = context.hospitalization
        problems.check(prescriptionType == null || (prescriptionType == OrderRpPrescriptionType.外来) == (hospitalization == null)) { "入外と処方の区分が合いません" }
        if (hospitalization == null) return OrderRpPrescriptionType.外来
        return prescriptionType ?: Prescriptions.defaultsFor(hospitalization.id, context.masterDate).prescriptionType
    }
}

data class Prescription(val rps: List<RpView>) : OrderContent

private const val SELF_INJECTION = "在宅自己注射"
private const val SELECTED = "（選）"
private const val GENERIC_NAME = "【般】"
private val MAX_PATCHES = BigDecimal(63)

@GraphQLDescription("処方箋に印字する内容")
data class PrescriptionSheet(
    @GraphQLDescription("「処方箋」。電子で発行したときは「処方内容（控え）」") val title: String,
    @GraphQLDescription("引換番号（UC-036）") val exchangeNumber: String?,
    val institutionName: String,
    val institutionAddress: String,
    val institutionPhoneNumber: String,
    val patientName: String,
    val patientBirthDate: LocalDate?,
    @GraphQLDescription("麻薬を含むときだけ印字する（BR-080）") val patientAddress: String?,
    val doctorName: String,
    @GraphQLDescription("麻薬を含むときだけ印字する（BR-080）") val narcoticLicenseNumber: String?,
    val issuedOn: LocalDate,
    @GraphQLDescription("使用期間の最後の日。交付日から数えて 4 日（BR-086）") val validUntil: LocalDate,
    @GraphQLDescription("リフィルで使える回数（BR-084）") val refillCount: Int?,
    val lines: List<String>,
    @GraphQLDescription("備考欄。自賠責の組合せで出した処方では、最初に「自賠責」と印字する（BR-364）") val remarks: List<String>,
    @GraphQLDescription("保険者番号。処方日に使った保険組合せのもの。自賠責、労災、自費では、保険と公費の項目を空にする（BR-086、BR-364）") val insurerNumber: String?,
    @GraphQLDescription("被保険者証などの記号") val insuranceSymbol: String?,
    @GraphQLDescription("被保険者証などの番号") val insuranceNumber: String?,
    @GraphQLDescription("本人か家族か") val relationship: PatientHealthInsuranceRelationship?,
    @GraphQLDescription("公費。適用の順序で並べる") val subsidies: List<PrescriptionSubsidy>,
) {
    /** 氏名と番号をログに出さない（NFR-022） */
    override fun toString() = "PrescriptionSheet"
}

object Prescriptions {
    fun defaultsFor(hospitalizationId: Long, startDate: LocalDate?): PrescriptionDefaults {
        val now = AppClock.now()
        val location = Hospitalizations.locationAt(hospitalizationId, now) ?: reject("病棟が決まっていません")
        return RegularPrescriptions.defaultsFor(location.wardId, startDate, now)
    }

    fun sheet(view: OrderView, accounted: AccountedInsurance): PrescriptionSheet = sheets(listOf(view), accounted).single()

    fun sheets(views: List<OrderView>, accounted: AccountedInsurance): List<PrescriptionSheet> {
        for ((issuedOn, all) in views.groupBy { checkPrintable(it) }) OtcSimilars.requireJudged(all.flatMap { (it.content as Prescription).rps }, issuedOn)
        val institution = MedicalInstitutionTable.get(actor().medicalInstitutionId)
        val patients = PatientTable.listByIds(views.map { it.order.patientId })
        val doctors = StaffTable.listByIds(views.map { it.order.doctorId })
        val issues = ElectronicPrescriptions.activeOf(views.map { it.order.id })
        val insurances = PrescriptionInsurances.of(views.map { it.order }, accounted)
        return views.map { view ->
            val order = view.order
            val rps = (view.content as Prescription).rps
            val patient = patients.getValue(order.patientId)
            val doctor = doctors.getValue(order.doctorId)
            val hasNarcotic = rps.any { rp -> rp.items.any { it.isNarcotic } }
            val issue = issues[order.id]
            val issuedOn = order.startDate!!
            val insurance = insurances.getValue(order.id)
            PrescriptionSheet(
                if (issue?.issueType == ElectronicPrescriptionIssueType.電子) "処方内容（控え）" else "処方箋", issue?.exchangeNumber,
                institution.name, institution.address, institution.phoneNumber, patient.name, patient.birthDate, patient.address.takeIf { hasNarcotic }, doctor.name,
                doctor.narcoticLicenseNumber.takeIf { hasNarcotic }, issuedOn, issuedOn.plusDays(3), order.refillCount, rps.flatMap(::linesOf),
                // 健康保険では調剤できないことを、薬局に知らせる（BR-364）
                listOfNotNull("自賠責".takeIf { insurance.combination?.isAutoLiability == true }) + rps.flatMap(::remarksOf),
                insurance.health?.insurerNumber, insurance.health?.symbol, insurance.health?.number, insurance.health?.relationship, insurance.subsidies,
            )
        }
    }

    /** 交付日を返す */
    private fun checkPrintable(view: OrderView): LocalDate {
        if (view.content !is Prescription) reject("処方のオーダーを選んでください")
        if (view.order.status == OrderStatus.未承認 || view.order.status in Orders.CLOSED) reject("医師が承認した処方だけを印刷できます")
        return view.order.startDate ?: reject("日付を決めてから印刷してください")
    }

    private fun linesOf(view: RpView): List<String> {
        val rp = view.rp
        val amount = when {
            rp.isAsNeeded && rp.repeatCount != null -> "${rp.repeatCount}回分"
            rp.days != null -> "${rp.days}日分"
            else -> null
        }
        return listOf("Rp ${rp.rpNumber}") +
            view.items.map { listOfNotNull(it.item.genericSubstitution?.let { s -> "［$s］" }, it.name, it.item.dose.stripTrailingZeros().toPlainString() + it.item.unit, it.otcSimilarJudgement?.let { j -> "［一部保険外療養 ${j.result}］" }).joinToString(" ") } +
            listOfNotNull(view.usageName, rp.usageNote, rp.bodySite, rp.dispensingInstruction?.name, amount).joinToString("　")
    }

    private fun remarksOf(view: RpView): List<String> = listOfNotNull(view.rp.excessReason?.let { "Rp ${view.rp.rpNumber} 上限を超える理由：$it" }) +
        view.items.flatMap { item ->
            listOfNotNull(
                item.item.noSubstitutionReason?.let { "${item.name} 変更不可の理由：$it" },
                item.item.comment?.takeIf { item.item.isCommentPrinted }?.let { "${item.name} $it" },
            )
        }
}

class PrescriptionQuery(private val accounted: AccountedInsurance) : Query {
    @GraphQLDescription("UC-034：自院で使える薬を探す。3 文字以上を入力する（BR-081）")
    fun searchMedicines(keyword: String, on: LocalDate? = null): List<UsableMedicine> {
        if (keyword.trim().length < 3) reject("3 文字以上を入力してください", "BR-081")
        return FacilityMedicines.usable(on ?: AppClock.today(), keyword.trim())
    }

    @GraphQLDescription("UC-034 BR-082：入院の処方の区分、開始日、日数の初期値")
    fun prescriptionDefaults(hospitalizationId: Long, startDate: LocalDate? = null): PrescriptionDefaults {
        Hospitalizations.requireStaying(hospitalizationId)
        return Prescriptions.defaultsFor(hospitalizationId, startDate)
    }

    @GraphQLDescription("UC-034 BR-086：処方箋に印字する内容")
    fun prescriptionSheet(orderId: Long): PrescriptionSheet = Prescriptions.sheet(OrderViews.of(OrderTable.get(orderId)), accounted)
}

class PrescriptionMutation : Mutation {
    @GraphQLDescription("UC-034：処方を出す")
    fun orderPrescription(header: OrderHeaderInput, input: PrescriptionInput): OrderView = OrderViews.of(Orders.place(header, input))
}
