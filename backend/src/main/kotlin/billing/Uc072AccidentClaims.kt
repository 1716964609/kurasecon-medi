package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.InsuranceCombinationTable
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitution
import com.sunlightjetrans.kurasecon.medi.karte.PatientAccidentInsurance
import com.sunlightjetrans.kurasecon.medi.karte.PatientAccidentInsuranceKind
import com.sunlightjetrans.kurasecon.medi.karte.PatientAccidentInsuranceTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientRules
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.RoomTable
import com.sunlightjetrans.kurasecon.medi.karte.period
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

/** 記録条件仕様の別表 14 */
enum class AccidentOutcome(internal val code: String) { 治ゆ("1"), 継続("3"), 転医("5"), 中止("7"), 死亡("9") }

/** 新継再別。記録条件仕様の別表 13 */
enum class AccidentContinuation(internal val code: String) { 初診("1"), 転医始診("3"), 継続("5"), 再発("7") }

/** 労働基準監督署。コードは、労災の記録条件仕様（令和 8 年 6 月版）の別表 21 */
data class LaborOffice(val bureauCode: String, val code: String, val name: String)

object LaborOffices {
    private const val SUFFIX = "労働基準監督署"
    val all: List<LaborOffice> by lazy {
        LaborOffices::class.java.getResourceAsStream("/labor_offices.csv")!!.bufferedReader().readLines().map { line -> line.split(",").let { LaborOffice(it[0], it[1], it[2]) } }
    }

    /** 同じ名前の監督署がいくつかあれば、医療機関のある都道府県のもの。決められなければ空 */
    fun find(name: String, prefecture: String): LaborOffice? {
        val found = all.filter { it.name == name || it.name == name + SUFFIX }
        return found.singleOrNull() ?: found.singleOrNull { it.bureauCode == prefecture }
    }
}

data class AccidentMonthInput(
    val yearMonth: String,
    @GraphQLDescription("外来と入院で内容が違うときは、分けて登録する") val scope: AccidentInsuranceMonthScope = AccidentInsuranceMonthScope.入外共通,
    val outcome: AccidentOutcome, val periodStart: LocalDate, val periodEnd: LocalDate,
    @GraphQLDescription("省けば、会計の内容から数える") val actualDays: Int? = null,
    val newOrContinued: AccidentContinuation, val claimCount: Int,
)

@GraphQLDescription("前月から求めた、当月の登録の案（A3）")
data class AccidentMonthSuggestion(
    val yearMonth: String, val scope: AccidentInsuranceMonthScope, val outcome: AccidentOutcome, val periodStart: LocalDate, val periodEnd: LocalDate, val newOrContinued: AccidentContinuation, val claimCount: Int,
)

data class AccidentInsuranceView(val insurance: PatientAccidentInsurance, @GraphQLDescription("新しい月の順") val months: List<AccidentInsuranceMonth>)

/** 労災保険の月ごとの登録（手順 1） */
object AccidentMonths {
    private fun ofInsurance(id: Long, month: YearMonth) = AccidentInsuranceMonthTable.list { (AccidentInsuranceMonthTable.patientAccidentInsuranceId eq id) and (AccidentInsuranceMonthTable.yearMonth eq month.toString()) }

    private fun requireShortTerm(insurance: PatientAccidentInsurance) {
        if (insurance.kind != PatientAccidentInsuranceKind.短期給付) reject("長期給付とアフターケアの請求ファイルは作れません。別の方法で請求してください", "BR-213")
    }

    fun save(insuranceId: Long, input: AccidentMonthInput): AccidentInsuranceMonth {
        val insurance = PatientAccidentInsuranceTable.lock(insuranceId)
        requireShortTerm(insurance)
        val month = parseYearMonth(input.yearMonth)
        validate {
            check(insurance.injuredOn == null || month >= YearMonth.from(insurance.injuredOn)) { "診療月が、負傷した月より前です" }
            check(month <= YearMonth.from(AppClock.today())) { "診療月は、当月より後にできません" }
            check(input.periodStart <= input.periodEnd) { "療養期間の末日が、初日より前です" }
            check(YearMonth.from(input.periodStart) == month && YearMonth.from(input.periodEnd) == month) { "療養期間は、診療月の中の日にしてください" }
            check(insurance.injuredOn == null || input.periodStart >= insurance.injuredOn) { "療養期間の初日が、負傷した日より前です" }
            check(input.actualDays == null || input.actualDays in 0..(ChronoUnit.DAYS.between(input.periodStart, input.periodEnd) + 1).coerceAtLeast(0)) { "診療実日数は、0 以上で、療養期間の日数までにしてください" }
            check(input.claimCount in 1..MAX_COUNT) { "請求回数は 1～$MAX_COUNT にしてください" }
        }
        val old = ofInsurance(insuranceId, month).find { it.scope == input.scope }
        val record = AccidentInsuranceMonth(old?.id ?: 0, insuranceId, month.toString(), input.scope, input.outcome.name, input.periodStart, input.periodEnd, input.actualDays, input.newOrContinued.name, input.claimCount)
        return if (old == null) AccidentInsuranceMonthTable.add(record) else AccidentInsuranceMonthTable.save(record)
    }

    /** A3：転帰と新継再別を前月から引き継ぎ、請求回数に 1 を足す */
    fun suggest(insuranceId: Long, month: YearMonth, scope: AccidentInsuranceMonthScope): AccidentMonthSuggestion {
        val insurance = PatientAccidentInsuranceTable.get(insuranceId)
        requireShortTerm(insurance)
        val all = ofInsurance(insuranceId, month.minusMonths(1))
        val previous = all.find { it.scope == scope } ?: all.find { it.scope == AccidentInsuranceMonthScope.入外共通 } ?: reject("前月の登録がないので、自動では入力できません")
        return AccidentMonthSuggestion(month.toString(), scope, AccidentOutcome.valueOf(previous.outcome), month.atDay(1), month.atEndOfMonth(), AccidentContinuation.valueOf(previous.newOrContinued), previous.claimCount + 1)
    }

    /** レセプトごとの労災保険と、その月の登録。入外で分けた登録を、共通の登録より先に使う */
    fun of(receipts: List<Receipt>): Map<Long, AccidentClaim> {
        val combinations = InsuranceCombinationTable.listByIds(receipts.map { it.insuranceCombinationId }.toSet())
        val insurances = PatientAccidentInsuranceTable.listByIds(combinations.values.mapNotNull { it.patientAccidentInsuranceId }.toSet())
        val months = AccidentInsuranceMonthTable.list { (AccidentInsuranceMonthTable.patientAccidentInsuranceId inList insurances.keys) and (AccidentInsuranceMonthTable.yearMonth inList receipts.map { it.treatmentMonth }.toSet()) }
            .associateBy { Triple(it.patientAccidentInsuranceId, it.yearMonth, it.scope) }
        return receipts.associate { receipt ->
            val insurance = insurances.getValue(combinations.getValue(receipt.insuranceCombinationId).patientAccidentInsuranceId!!)
            fun find(scope: AccidentInsuranceMonthScope) = months[Triple(insurance.id, receipt.treatmentMonth, scope)]
            receipt.id to AccidentClaim(insurance, find(AccidentInsuranceMonthScope.valueOf(receipt.scope.name)) ?: find(AccidentInsuranceMonthScope.入外共通))
        }
    }

    private const val MAX_COUNT = 999
}

/** 労災の請求ファイルの作成（手順 3・4）。提出は、ほかの請求ファイルと同じ */
object AccidentClaimFiles {
    /** 記録条件仕様で、一つの請求書に付けられる枚数 */
    private const val MAX_RECEIPTS = 997
    private const val MAX_FILES = 99
    private val ACCIDENT_CODE = Regex("[0-9]{7}")

    /** 一つのファイルにまとめる単位。初回分と継続分、単価の違うものは、一つの請求書にできない。月の登録がないものは、初回分のファイルのエラーにする */
    private data class Group(val office: String, val isFirst: Boolean, val isTaxExempt: Boolean)

    private fun groupOf(receipt: Receipt, claim: AccidentClaim, institution: MedicalInstitution) =
        Group(claim.insurance.laborOffice?.trim().orEmpty(), (claim.month?.claimCount ?: 1) == 1, AccidentPrice.isTaxExemptOn(institution, receipt.periodEnd))

    fun start(claimMonth: YearMonth, scope: UkeFileScope, institution: MedicalInstitution): List<UkeFile> {
        validate {
            check(institution.accidentInsuranceCode?.matches(ACCIDENT_CODE) == true) { "労災保険指定機関番号を、7 桁の数字で登録してください" }
            check(!institution.administratorName.isNullOrBlank()) { "医療機関の責任者を登録してください" }
        }
        val targets = ClaimFiles.targetsOf(claimMonth, UkeFilePayer.労災, scope)
        val claims = AccidentMonths.of(targets)
        val patients = PatientTable.listByIds(targets.map { it.patientId }.toSet())
        // 短期給付でないものは、どのファイルにも入れられない（BR-213）
        val (usable, others) = targets.partition { claims.getValue(it.id).insurance.kind == PatientAccidentInsuranceKind.短期給付 }
        if (targets.isEmpty()) reject("労災のレセプトがありません")
        if (usable.isEmpty()) reject("短期給付の労災のレセプトがありません。長期給付とアフターケアは、別の方法で請求してください", "BR-213")
        val without = usable.filter { claims.getValue(it.id).insurance.laborOffice.isNullOrBlank() }
        if (without.isNotEmpty()) {
            reject("労働基準監督署が登録されていない患者がいるので、ファイルを作れません（患者番号：${without.map { patients.getValue(it.patientId).patientNumber }.distinct().joinToString("、")}）", "BR-215")
        }
        val groups = usable.groupBy { groupOf(it, claims.getValue(it.id), institution) }.toSortedMap(compareBy({ it.office }, { !it.isFirst }, { it.isTaxExempt })).flatMap { (group, own) -> own.chunked(MAX_RECEIPTS).map { group to it } }
        var number = UkeFileTable.list { (UkeFileTable.claimMonth eq claimMonth.toString()) and (UkeFileTable.payer eq UkeFilePayer.労災) }.maxOfOrNull { it.fileName.substring(4, 6).toInt() } ?: 0
        if (number + groups.size > MAX_FILES) reject("この請求月に作れる労災のファイルは、$MAX_FILES 個までです")
        return groups.mapIndexed { i, (group, own) ->
            val name = "RREC%02d00.UKE".format(++number)
            val file = UkeFileTable.add(UkeFile(0, institutionId(), claimMonth.toString(), UkeFilePayer.労災, UkeFilePurpose.請求用, scope, group.office, name, null, UkeFileStatus.作成中, 0, 0, null, null, null, AppClock.now()))
            // ファイルに入れるものを、レセプトの側で覚えておく。長期給付などは、最初のファイルのエラーとして示す
            (own + if (i == 0) others else emptyList()).forEach { ReceiptTable.overwrite(it.copy(ukeFileId = file.id)) }
            enqueue(Topic.請求ファイル作成, file.id)
            file
        }
    }

    fun writerOf(targets: List<Receipt>, institution: MedicalInstitution): AccidentUkeWriter {
        val claims = AccidentMonths.of(targets)
        val first = targets.firstOrNull { claims.getValue(it.id).insurance.kind == PatientAccidentInsuranceKind.短期給付 } ?: targets.first()
        val group = groupOf(first, claims.getValue(first.id), institution)
        val today = AppClock.today()
        val beds = RoomTable.listAll().filter { today in it.period }.sumOf { it.bedCount }
        val office = if (group.isFirst) LaborOffices.find(group.office, institution.institutionCode.take(2)) else null
        return AccidentUkeWriter(institution, AccidentClaimHeader(targets.maxOf { YearMonth.parse(it.treatmentMonth) }, group.isTaxExempt, beds, office), claims)
    }
}

class AccidentClaimQuery : Query {
    @GraphQLDescription("UC-072 手順 1：患者の労災保険と、月ごとの登録")
    fun accidentInsuranceMonths(patientId: Long): List<AccidentInsuranceView> {
        PatientTable.get(patientId)
        val insurances = PatientAccidentInsuranceTable.list { PatientAccidentInsuranceTable.patientId eq patientId }.sortedBy { it.id }
        val months = AccidentInsuranceMonthTable.list { AccidentInsuranceMonthTable.patientAccidentInsuranceId inList insurances.map { it.id } }.sortedWith(compareByDescending<AccidentInsuranceMonth> { it.yearMonth }.thenBy { it.scope }).groupBy { it.patientAccidentInsuranceId }
        return insurances.map { AccidentInsuranceView(it, months[it.id].orEmpty()) }
    }

    @GraphQLDescription("UC-072 A3：前月の登録から、当月の療養期間、転帰、新継再別、請求回数を求める。保存はしない")
    fun suggestAccidentInsuranceMonth(accidentInsuranceId: Long, yearMonth: String, scope: AccidentInsuranceMonthScope = AccidentInsuranceMonthScope.入外共通): AccidentMonthSuggestion =
        AccidentMonths.suggest(accidentInsuranceId, parseYearMonth(yearMonth), scope)

    @GraphQLDescription("UC-072 BR-215：労働基準監督署の名前。労災保険の登録で選ぶ")
    fun laborOffices(name: String): List<LaborOffice> = LaborOffices.all.filter { name in it.name }
}

class AccidentClaimMutation(private val files: ClaimFiles) : Mutation {
    @GraphQLDescription("UC-072 手順 1：労災保険の、診療月ごとの内容を登録する。同じ月・同じ区分があれば直す。削除はできない")
    fun saveAccidentInsuranceMonth(accidentInsuranceId: Long, input: AccidentMonthInput): AccidentInsuranceMonth = AccidentMonths.save(accidentInsuranceId, input)

    @GraphQLDescription("UC-072 手順 3：労災の請求ファイルを、労働基準監督署ごとに、裏側で作り始める。進み具合とエラーは claimFile で見て、submitClaimFile で提出する")
    fun startAccidentClaimFiles(claimMonth: String, scope: UkeFileScope = UkeFileScope.入外両方): List<ClaimFileView> = files.view(files.startAccident(parseYearMonth(claimMonth), scope))
}
