package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import com.sunlightjetrans.kurasecon.medi.common.Timeline
import com.sunlightjetrans.kurasecon.medi.common.duplicatesBy
import com.sunlightjetrans.kurasecon.medi.common.isValidAfter
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseMaster
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseMasterTable
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import com.sunlightjetrans.kurasecon.medi.order.AgeLimit
import com.sunlightjetrans.kurasecon.medi.order.ChoiceCondition
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMaster
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMasterPriceType
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterFacilityKind
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterItemKind
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterPointType
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterSetting
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterDosageForm
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.inList

data class ProcedureRow(
    val code: String,
    val name: String,
    val points: BigDecimal,
    val pointType: MedicalProcedureMasterPointType = MedicalProcedureMasterPointType.点数,
    val categoryCode: String,
    @GraphQLDescription("点数表の区分番号（K○○○ など）") val sectionCode: String? = null,
    @GraphQLDescription("DPC の点数に含まれるか（国のマスターの DPC 適用区分）") val isDpcBundled: Boolean? = null,
    @GraphQLDescription("きざみ値の下限値（項番 31）。数量で点数が変わる行為では、四つの値をすべて入れる") val stepFrom: Int? = null,
    @GraphQLDescription("きざみ値の上限値（項番 32）") val stepTo: Int? = null,
    @GraphQLDescription("きざみ値（項番 33）") val stepSize: Int? = null,
    @GraphQLDescription("きざみ点数（項番 34）") val stepPoints: BigDecimal? = null,
    @GraphQLDescription("名称の読み") val kana: String? = null,
    val itemKind: MedicalProcedureMasterItemKind? = null,
    @GraphQLDescription("入院か外来の一方でだけ算定できるとき、そのほう") val setting: MedicalProcedureMasterSetting? = null,
    @GraphQLDescription("病院か診療所の一方でだけ算定できるとき、そのほう") val facilityKind: MedicalProcedureMasterFacilityKind? = null,
    @GraphQLDescription("年齢の下限。6歳、生後28日 など") val ageFrom: String? = null,
    @GraphQLDescription("年齢の上限（この年齢になる前の日まで）。6歳、生後28日、6歳の翌月、就学 など") val ageTo: String? = null,
    val blocksOutpatientManagement: Boolean? = null,
    val judgmentGroup: String? = null,
    val testGroup: String? = null,
    val needsNotification: Boolean? = null,
    val facilityCriterion: String? = null,
    @GraphQLDescription("区分番号の中の項目の番号（1、3イ、注3 など）") val itemNumber: String? = null,
    @GraphQLDescription("同じ区分の中で、この項目を選ぶ条件。「面積>=100; 面積<=499.99」「部位=上腕|前腕」のように書く") val choiceCondition: String? = null,
    @GraphQLDescription("割合の加算と減算を掛ける区分番号。「,」で並べる。「K000～K617-6」は続き、「K633/4」は区分の中の番号、「-」で始まるものは除くもの。「-注」は注の加算を除く。空なら、この項目と同じ区分（BR-529）") val rateSections: String? = null,
) {
    internal fun toRecord(from: LocalDate) = MedicalProcedureMaster(
        0, code, name, points.yen(), pointType, categoryCode, from, null, sectionCode, isDpcBundled, stepFrom, stepTo, stepSize, stepPoints?.yen(),
        kana, itemKind, setting, facilityKind, ageFrom, ageTo, blocksOutpatientManagement, judgmentGroup, testGroup, needsNotification, facilityCriterion, itemNumber, choiceCondition, rateSections,
    )

    internal fun choiceProblem(): String? = choiceCondition?.takeIf { !ChoiceCondition.isValid(it) }?.let { "項目を選ぶ条件「$it」の書き方が正しくありません" }

    internal fun ageProblem(): String? = listOfNotNull(ageFrom, ageTo).firstOrNull { AgeLimit.parse(it) == null }?.let { "年齢「$it」は使えません。「6歳」「生後28日」「6歳の翌月」「就学」のように書いてください" }

    internal fun rateProblem(): String? = rateSections?.takeIf { !RateTargets(it).isValid }?.let { "割合を掛ける区分「$it」の書き方が正しくありません" }

    /** きざみ値の四つは、すべて入っているか、すべて空かのどちらかとする */
    internal fun stepProblem(): String? {
        val steps = listOf(stepFrom, stepTo, stepSize, stepPoints)
        return when {
            steps.all { it == null } -> null
            steps.any { it == null } -> "きざみ値の下限値、上限値、きざみ値、きざみ点数は、すべて入れるか、すべて空にしてください"
            stepFrom!! < 0 || stepTo!! < stepFrom || stepSize!! < 1 || stepPoints!!.signum() < 0 -> "きざみ値の範囲が正しくありません"
            else -> null
        }
    }
}

data class MedicineRow(
    val code: String,
    val name: String,
    val unit: String,
    val price: BigDecimal,
    val dosageForm: MedicineMasterDosageForm,
    val isNarcotic: Boolean = false,
    val isOriginalWithGeneric: Boolean = false,
    val maxDays: Int? = null,
    val isRefillable: Boolean = false,
    val isSelfInjectable: Boolean = false,
    val isBiosimilar: Boolean = false,
    @GraphQLDescription("薬価基準収載医薬品コード（12 桁）") val listCode: String? = null,
    @GraphQLDescription("成分名") val ingredient: String? = null,
)

data class EquipmentRow(val code: String, val name: String, val unit: String? = null, val price: BigDecimal, val priceType: EquipmentMasterPriceType? = null)
data class CommentRow(val code: String, val text: String, val needsValue: Boolean = false)
data class DiseaseRow(val code: String, val name: String, val icd10Code: String? = null, val isSpecificDisease: Boolean = false)

@GraphQLDescription("国のファイル一式。渡さなかった種類は、前の版のまま続ける。渡した種類は、廃止するコードを除いて全件を入れる")
data class NationalMasterFiles(
    val name: String,
    val effectiveFrom: LocalDate,
    val procedures: List<ProcedureRow>? = null,
    val medicines: List<MedicineRow>? = null,
    val equipment: List<EquipmentRow>? = null,
    val comments: List<CommentRow>? = null,
    val diseases: List<DiseaseRow>? = null,
    @GraphQLDescription("この版で廃止するコード") val abolishedCodes: List<String> = emptyList(),
)

data class MasterDifference(
    val master: String, val code: String, val change: String,
    @GraphQLDescription("前の内容。「変更」では、名称と点数や薬価の後に、変わった項目だけを書く（BR-276）") val before: String?,
    @GraphQLDescription("新しい内容。書き方は before と同じ") val after: String?,
)
data class ImportPreview(
    @GraphQLDescription("登録できない理由。空なら登録できる") val problems: List<String>,
    val differences: List<MasterDifference>,
)

/** 期間を持つ三つのマスターを同じ手順で扱う */
private class DatedMaster<R : Any>(
    val label: String,
    val table: RecordTable<R>,
    val timeline: Timeline<R, String>,
    val code: (R) -> String,
    val summary: (R) -> String,
    val details: (R) -> List<Pair<String, String>>,
    val rows: List<R>?,
    private val from: LocalDate,
) {
    /** 終わった内容は読まない。前の版と比べるので、適用開始日の前日か、それより後に有効な行はすべて読む */
    val existing: List<R> by lazy {
        @Suppress("UNCHECKED_CAST")
        val validTo = table.columns.first { it.name == "valid_to" } as Column<LocalDate?>
        table.list { isValidAfter(validTo, from.minusDays(1)) }
    }
}

class NationalMasterImport(private val files: NationalMasterFiles) {
    private val from = files.effectiveFrom
    private val dated = listOf<DatedMaster<*>>(
        DatedMaster(
            "点数", MedicalProcedureMasterTable, procedureTimeline, { it.code }, { "${it.name} ${it.points}（${it.pointType}）${stepsOf(it)}" },
            {
                listOf(
                    "診療識別" to it.categoryCode, "区分番号" to (it.sectionCode ?: NONE),
                    "DPC" to when (it.isDpcBundled) { true -> "含まれる"; false -> "出来高"; null -> NONE },
                    "読み" to (it.kana ?: NONE), "種類" to (it.itemKind?.name ?: NONE), "入外" to (it.setting?.name ?: NONE), "医療機関" to (it.facilityKind?.name ?: NONE),
                    "年齢" to (AgeLimit.describe(it.ageFrom, it.ageTo) ?: NONE), "外来管理加算" to when (it.blocksOutpatientManagement) { true -> "算定できなくなる"; false -> "影響しない"; null -> NONE },
                    "判断料" to (it.judgmentGroup ?: NONE), "まとめ" to (it.testGroup ?: NONE), "届出" to when (it.needsNotification) { true -> "必要"; false -> "不要"; null -> NONE }, "施設基準" to (it.facilityCriterion ?: NONE),
                )
            },
            files.procedures?.map { it.toRecord(from) }, from,
        ),
        DatedMaster(
            "医薬品", MedicineMasterTable, medicineTimeline, { it.code }, { "${it.name} ${it.price}円/${it.unit}" },
            {
                listOf(
                    "剤形" to it.dosageForm.name, "麻薬" to yesNo(it.isNarcotic), "後発品のある先発品" to yesNo(it.isOriginalWithGeneric),
                    "投薬日数の上限" to (it.maxDays?.let { days -> "$days 日" } ?: NONE), "リフィル" to yesNo(it.isRefillable), "在宅自己注射" to yesNo(it.isSelfInjectable), "バイオ後続品" to yesNo(it.isBiosimilar),
                )
            },
            files.medicines?.map {
                MedicineMaster(
                    0, it.code, it.name, it.unit, it.price.yen(), it.dosageForm, it.isNarcotic, it.isOriginalWithGeneric, it.maxDays,
                    it.isRefillable, it.isSelfInjectable, it.isBiosimilar, from, listCode = it.listCode, ingredient = it.ingredient,
                )
            }, from,
        ),
        DatedMaster(
            "器材", EquipmentMasterTable, equipmentTimeline, { it.code }, { "${it.name} ${it.price}円" }, { listOf("単位" to (it.unit ?: NONE), "価格の意味" to (it.priceType ?: EquipmentMasterPriceType.金額).name) },
            files.equipment?.map { EquipmentMaster(0, it.code, it.name, it.unit, it.price.yen(), from, priceType = it.priceType) }, from,
        ),
    )

    private fun stepsOf(procedure: MedicalProcedureMaster) =
        procedure.stepSize?.let { "、${procedure.stepFrom}～${procedure.stepTo} は $it ごとに ${procedure.stepPoints}" }.orEmpty()

    fun preview(): ImportPreview {
        val problems = mutableListOf<String>()
        files.procedures.orEmpty().forEach { row -> (listOfNotNull(row.stepProblem(), row.ageProblem(), row.choiceProblem(), row.rateProblem())).forEach { problems += "点数 ${row.code}：$it" } }
        val differences = mutableListOf<MasterDifference>()
        dated.forEach { inspect(it, problems, differences) }
        val comments = commentsIn(files.comments).mapValues { (_, old) -> CommentRow(old.code, old.text, old.needsValue) }
        inspectUndated("コメント", files.comments, { it.code }, comments, { it.text }, { listOf("記入" to if (it.needsValue) "必要" else "不要") }, problems, differences)
        val diseases = diseasesIn(files.diseases).mapValues { (_, old) -> DiseaseRow(old.code, old.name, old.icd10Code, old.isSpecificDisease) }
        inspectUndated("病名", files.diseases, { it.code }, diseases, { it.name }, { listOf("ICD-10" to (it.icd10Code ?: NONE), "特定疾患" to yesNo(it.isSpecificDisease)) }, problems, differences)
        val confirmed = ScoreTableRevisionTable.listAll().any { it.effectiveFrom == from && it.status == ScoreTableRevisionStatus.確定 }
        if (confirmed) problems += "適用開始日 $from の版は、すでに確定しています"
        return ImportPreview(problems, differences)
    }

    private fun <R : Any> inspect(master: DatedMaster<R>, problems: MutableList<String>, differences: MutableList<MasterDifference>) {
        val rows = master.rows ?: return
        rows.duplicatesBy(master.code).forEach { problems += "${master.label} $it：同じコードが 2 件以上あります" }
        master.timeline.overlapping(master.existing, rows, from).forEach { problems += "${master.label} $it：$from より後に始まる内容と期間が重なります" }
        val codes = rows.map(master.code).toSet()
        val abolished = files.abolishedCodes.toSet()
        for (code in codes intersect abolished) problems += "${master.label} $code：廃止するコードがファイルにも入っています"
        for ((code, old) in currentBefore(master) - codes) {
            if (code in abolished) differences += MasterDifference(master.label, code, "廃止", master.summary(old), null)
            else problems += "${master.label} $code：前の版にあるコードが抜けています"
        }
        master.timeline.changes(master.existing, rows, from).forEach { (before, after) ->
            differences += difference(master.label, master.code(after!!), before, after, master.summary, master.details)
        }
    }

    /** BR-276：名称と点数のほかは、変わった項目だけを書き足す。前と後が同じ文字にならないようにする */
    private fun <R : Any> difference(label: String, code: String, before: R?, after: R, summary: (R) -> String, details: (R) -> List<Pair<String, String>>): MasterDifference {
        if (before == null) return MasterDifference(label, code, "追加", null, summary(after))
        val changed = details(before).zip(details(after)).filter { (old, new) -> old != new }
        fun text(record: R, items: List<Pair<String, String>>) = summary(record) + items.joinToString("") { (name, value) -> "、$name：$value" }
        return MasterDifference(label, code, "変更", text(before, changed.map { it.first }), text(after, changed.map { it.second }))
    }

    private fun yesNo(value: Boolean) = if (value) "はい" else "いいえ"

    private fun <R : Any> currentBefore(master: DatedMaster<R>): Map<String, R> =
        master.timeline.currentOn(master.existing, from.minusDays(1))

    private fun <I : Any> inspectUndated(
        label: String, rows: List<I>?, code: (I) -> String, existing: Map<String, I>, summary: (I) -> String, details: (I) -> List<Pair<String, String>>,
        problems: MutableList<String>, differences: MutableList<MasterDifference>,
    ) {
        if (rows == null) return
        rows.duplicatesBy(code).forEach { problems += "$label $it：同じコードが 2 件以上あります" }
        for (row in rows) {
            val before = existing[code(row)]
            if (before != row) differences += difference(label, code(row), before, row, summary, details)
        }
    }

    fun register(): ScoreTableRevision {
        if (files.name.isBlank()) reject("版の名称を入力してください")
        val preview = preview()
        Problems().apply { preview.problems.forEach { add(it, "BR-009") } }.throwIfAny()
        dated.forEach { store(it) }
        files.comments?.let(::storeComments)
        files.diseases?.let(::storeDiseases)
        val waiting = ScoreTableRevisionTable.listAll().lastOrNull { it.effectiveFrom == from && it.name == files.name }
        return waiting ?: ScoreTableRevisionTable.add(ScoreTableRevision(0, files.name, from, ScoreTableRevisionStatus.準備中))
    }

    private fun <R : Any> store(master: DatedMaster<R>) {
        val rows = master.rows ?: return
        val abolished = currentBefore(master).filterKeys { it in files.abolishedCodes }.values.toList()
        master.timeline.end(abolished, from)
        master.timeline.replace(master.existing, rows, from)
    }

    private fun commentsIn(rows: List<CommentRow>?) =
        rows.orEmpty().chunked(CHUNK).flatMap { part -> CommentMasterTable.list { CommentMasterTable.code inList part.map { it.code } } }.associateBy { it.code }

    private fun diseasesIn(rows: List<DiseaseRow>?) =
        rows.orEmpty().chunked(CHUNK).flatMap { part -> DiseaseMasterTable.list { DiseaseMasterTable.code inList part.map { it.code } } }.associateBy { it.code }

    private companion object {
        const val CHUNK = 5000
        const val NONE = "なし"
    }

    /** コメントと病名には期間がないので、コードごとに 1 件を保つ */
    private fun storeComments(rows: List<CommentRow>) {
        val existing = commentsIn(rows)
        val (known, new) = rows.map { CommentMaster(existing[it.code]?.id ?: 0, it.code, it.text, it.needsValue) }.partition { it.id != 0L }
        known.filter { it != existing[it.code] }.forEach(CommentMasterTable::overwrite)
        CommentMasterTable.addAll(new)
    }

    private fun storeDiseases(rows: List<DiseaseRow>) {
        val existing = diseasesIn(rows)
        val (known, new) = rows.map { DiseaseMaster(existing[it.code]?.id ?: 0, it.code, it.name, it.icd10Code, it.isSpecificDisease) }
            .partition { it.id != 0L }
        known.filter { it != existing[it.code] }.forEach(DiseaseMasterTable::overwrite)
        DiseaseMasterTable.addAll(new)
    }
}

/** データベースの桁（小数 2 桁）にそろえる。桁が足りなくなる値は受け取らない */
fun BigDecimal.yen(): BigDecimal =
    runCatching { setScale(2, RoundingMode.UNNECESSARY) }.getOrElse { reject("金額と点数は、小数 2 桁までにしてください") }

class NationalMasterQuery : Query {
    @GraphQLDescription("UC-004：点数表の版の一覧")
    fun scoreTableRevisions(): List<ScoreTableRevision> = ScoreTableRevisionTable.listAll()

    @GraphQLDescription("UC-004：国のファイルを検査し、前の版との差分を見る。まだ登録しない")
    fun previewNationalMasters(files: NationalMasterFiles): ImportPreview {
        requirePermission(MASTER_EDIT)
        return NationalMasterImport(files).preview()
    }

    @GraphQLDescription("その日に計算で使う点数。「準備中」の版の内容は出ない")
    fun procedureOn(code: String, date: LocalDate): MedicalProcedureMaster? = MasterCatalog().procedureOn(code, date)

    @GraphQLDescription("その日に計算で使う薬価。「準備中」の版の内容は出ない")
    fun medicineOn(code: String, date: LocalDate): MedicineMaster? = MasterCatalog().medicineOn(code, date)
}

class NationalMasterMutation : Mutation {
    @GraphQLDescription("UC-004：国のマスターを一つの版として登録する。状態は「準備中」になる。同じ適用開始日でもう一度登録すると、訂正になる")
    fun importNationalMasters(files: NationalMasterFiles): ScoreTableRevision {
        requirePermission(MASTER_EDIT)
        return NationalMasterImport(files).register()
    }
}
