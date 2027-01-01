package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.compoundAnd
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less

data class MeasurementOptionInput(val label: String, val score: Int? = null)

data class NormalRangeInput(val ageGroup: NormalRangeAgeGroup, val lowerLimit: BigDecimal? = null, val upperLimit: BigDecimal? = null)

data class MeasurementItemInput(
    val section: String? = null,
    val name: String,
    @GraphQLDescription("入力形式。後から変更できない（BR-070）") val inputType: MeasurementItemInputType,
    val unit: String? = null,
    val description: String? = null,
    @GraphQLDescription("小数点以下の桁数。省けば整数") val decimalPlaces: Int? = null,
    @GraphQLDescription("合計の方法。入力形式が「合計」のときだけ入れる") val aggregateMethod: MeasurementItemAggregateMethod? = null,
    val isVisibleByDefault: Boolean = true,
    val isRequired: Boolean = false,
    @GraphQLDescription("選択肢。後から変更できない（BR-070）") val options: List<MeasurementOptionInput> = emptyList(),
    val normalRanges: List<NormalRangeInput> = emptyList(),
)

@GraphQLDescription("登録した後でも変えられる内容。入力形式と選択肢は変えられない（BR-070）")
data class MeasurementItemChangeInput(
    val section: String? = null,
    val name: String,
    val description: String? = null,
    val isVisibleByDefault: Boolean = true,
    val isRequired: Boolean = false,
)

data class MeasurementValueInput(
    val measurementItemId: Long,
    @GraphQLDescription("値。血糖は、1 人ずつの入力では「Hi」と「Lo」も受け付ける（BR-251）。選択肢は表示の文字で、複数のときは改行で区切る。ファイルは患者のファイルの番号") val value: String,
    val memo: String? = null,
)

data class MeasurementInput(
    val measurementCategoryId: Long,
    @GraphQLDescription("記録日時。省けば今") val recordedAt: OffsetDateTime? = null,
    val values: List<MeasurementValueInput>,
)

data class WardMeasurementRow(val patientId: Long, val recordedAt: OffsetDateTime? = null, val values: List<MeasurementValueInput>)

data class MedicalCategoryInput(
    @GraphQLDescription("対象区分") val targetCategory: String,
    @GraphQLDescription("医療区分（1～3）") val medicalCategory: Int,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
)

data class MeasurementItemView(
    val item: MeasurementItem,
    val options: List<MeasurementItemOption>,
    @GraphQLDescription("最新の正常範囲（BR-071）") val normalRanges: List<NormalRange>,
)

data class MeasurementCategoryView(val category: MeasurementCategory, val items: List<MeasurementItemView>)

data class MeasurementSheetItem(
    val item: MeasurementItem,
    val options: List<MeasurementItemOption>,
    @GraphQLDescription("この患者に表示するか") val isVisible: Boolean,
    @GraphQLDescription("この患者の年齢区分の正常範囲。生年月日がなければ空（BR-069）") val normalRange: NormalRange?,
)

@GraphQLDescription("1 人の患者の、入力する項目")
data class MeasurementSheet(val patient: Patient, val items: List<MeasurementSheetItem>)

data class MeasurementView(
    val record: MeasurementRecord,
    val recordedBy: String,
    val values: List<MeasurementValue>,
    @GraphQLDescription("最後に編集した職員。直したことがなければ空で、履歴の印を出さない（BR-235）") val updatedBy: String?,
)

@GraphQLDescription("直す前の内容（BR-235）")
data class MeasurementRevisionView(val revision: MeasurementRecordRevision, val editedBy: String)

/** 一つの分類の項目、選択肢、正常範囲。何人分を入力しても、一度だけ読む */
class MeasurementForm private constructor(
    val items: List<MeasurementItem>,
    private val options: Map<Long, List<MeasurementItemOption>>,
    private val ranges: Map<Long, List<NormalRange>>,
) {
    fun view() = items.map { MeasurementItemView(it, optionsOf(it), latestRanges(it)) }

    fun optionsOf(item: MeasurementItem) = options[item.id].orEmpty()
    private fun latestRanges(item: MeasurementItem) = ranges[item.id].orEmpty().filter { it.validTo == null }

    private fun groupOn(patient: Patient, date: LocalDate): NormalRangeAgeGroup? = patient.birthDate?.let { Ages.yearsOn(it, date) }?.let {
        when {
            it < 1 -> NormalRangeAgeGroup.乳児
            it < 7 -> NormalRangeAgeGroup.幼児
            it < 13 -> NormalRangeAgeGroup.学童
            else -> NormalRangeAgeGroup.成人
        }
    }

    /** BR-069：生年月日がなければ、範囲を示さない */
    fun latestRange(item: MeasurementItem, patient: Patient): NormalRange? =
        groupOn(patient, AppClock.today())?.let { group -> latestRanges(item).firstOrNull { it.ageGroup == group } }

    /** BR-066、BR-071：実施した日の年齢区分と、その日の範囲で判定する */
    private fun flag(item: MeasurementItem, value: BigDecimal, patient: Patient, date: LocalDate): MeasurementValueAbnormalFlag? {
        val group = groupOn(patient, date) ?: return null
        val range = ranges[item.id].orEmpty().firstOrNull { it.ageGroup == group && date in Period(it.validFrom, it.validTo) } ?: return null
        return when {
            range.upperLimit != null && value > range.upperLimit -> MeasurementValueAbnormalFlag.H
            range.lowerLimit != null && value < range.lowerLimit -> MeasurementValueAbnormalFlag.L
            else -> null
        }
    }

    /**
     * 入力を確かめ、判定と合計を付けて返す。
     * [kept] は、直す前の値。廃止した項目の値は変えずに残し（BR-070）、判定だけをやり直す（BR-236）
     */
    fun judge(
        problems: Problems, patient: Patient, at: OffsetDateTime, inputs: List<MeasurementValueInput>, hidden: Set<Long> = emptySet(), kept: List<MeasurementValue> = emptyList(),
        isBulk: Boolean = false,
    ): List<MeasurementValue> {
        val today = AppClock.today()
        val byId = items.associateBy { it.id }
        val frozen = kept.filter { byId.getValue(it.measurementItemId).isAbolishedOn(today) }.map {
            val item = byId.getValue(it.measurementItemId)
            it.copy(id = 0, abnormalFlag = flagOf(item, it.value, patient, at.toJstDate()))
        }
        val filled = inputs.filter { it.value.isNotBlank() }
        problems.check(filled.distinctBy { it.measurementItemId }.size == filled.size) { "同じ項目を二度入力しています" }
        val entered = filled.mapNotNull { input ->
            val item = byId[input.measurementItemId]
            when {
                item == null -> problems.add("この分類にない項目が入っています")
                item.isAbolishedOn(today) -> problems.add("「${item.name}」は廃止した項目なので、入力も変更もできません", "BR-070")
                item.inputType == MeasurementItemInputType.合計 -> problems.add("「${item.name}」は自動で計算するので、入力できません")
                else -> return@mapNotNull normalize(problems, item, input.value.trim(), patient.id, isBulk)
                    ?.let { MeasurementValue(0, 0, item.id, it, flagOf(item, it, patient, at.toJstDate()), input.memo?.ifBlank { null }) }
            }
            null
        }
        items.filter { it.isRequired && it.inputType != MeasurementItemInputType.合計 && !it.isAbolishedOn(today) && it.id !in hidden }
            .filter { item -> filled.none { it.measurementItemId == item.id } }.forEach { problems.add("「${it.name}」を入力してください") }
        problems.check(filled.isNotEmpty() || frozen.isNotEmpty()) { "値を一つ以上入力してください" }
        val values = entered + frozen
        val totals = items.filter { it.inputType == MeasurementItemInputType.合計 && !it.isAbolishedOn(today) }.mapNotNull { total ->
            val numbers = values.mapNotNull { v ->
                val item = byId.getValue(v.measurementItemId)
                if (item.section == total.section && item.inputType != MeasurementItemInputType.合計) scoreOf(item, v.value) else null
            }
            if (numbers.isEmpty()) null
            else aggregate(total, numbers).let { MeasurementValue(0, 0, total.id, it.toPlainString(), flag(total, it, patient, at.toJstDate())) }
        }
        return values + totals
    }

    private fun aggregate(total: MeasurementItem, numbers: List<BigDecimal>): BigDecimal {
        val sum = numbers.reduce(BigDecimal::add)
        return when (total.aggregateMethod!!) {
            MeasurementItemAggregateMethod.合計 -> sum
            MeasurementItemAggregateMethod.平均 -> sum.divide(BigDecimal(numbers.size), total.decimalPlaces ?: 0, RoundingMode.HALF_UP)
            MeasurementItemAggregateMethod.最大 -> numbers.max()
            MeasurementItemAggregateMethod.最小 -> numbers.min()
        }
    }

    /** BR-251：「Hi」と「Lo」は、正常範囲によらずに印が決まる */
    private fun flagOf(item: MeasurementItem, value: String, patient: Patient, date: LocalDate): MeasurementValueAbnormalFlag? = when (item.inputType) {
        MeasurementItemInputType.数字, MeasurementItemInputType.合計 -> OUT_OF_RANGE[value] ?: flag(item, value.toBigDecimal(), patient, date)
        else -> null
    }

    private fun scoreOf(item: MeasurementItem, value: String): BigDecimal? = when (item.inputType) {
        MeasurementItemInputType.数字 -> if (value in OUT_OF_RANGE) null else value.toBigDecimal()
        MeasurementItemInputType.単一選択, MeasurementItemInputType.複数選択 -> {
            val chosen = value.lines().toSet()
            optionsOf(item).filter { it.label in chosen }.mapNotNull { it.score }.takeIf { it.isNotEmpty() }?.sum()?.toBigDecimal()
        }
        else -> null
    }

    private fun normalize(problems: Problems, item: MeasurementItem, value: String, patientId: Long, isBulk: Boolean): String? {
        fun wrong(reason: String): String? = null.also { problems.add("「${item.name}」$reason") }
        fun <T> parsed(example: String, parse: () -> T): String? = runCatching(parse).getOrNull()?.toString() ?: wrong("は「$example」の形で入力してください")
        return when (item.inputType) {
            MeasurementItemInputType.文字 -> value
            MeasurementItemInputType.数字 -> {
                if (item.acceptsOutOfRange && !isBulk && value in OUT_OF_RANGE) return value
                val places = item.decimalPlaces ?: 0
                val number = value.takeIf { NUMBER.matches(it) }?.toBigDecimal()
                    ?: return wrong(if (item.acceptsOutOfRange && !isBulk) "は数字か「Hi」「Lo」で入力してください" else "は数字で入力してください")
                if (number.stripTrailingZeros().scale() > places) return wrong(if (places == 0) "は整数で入力してください" else "は小数 $places 桁までで入力してください")
                number.setScale(places).toPlainString()
            }
            MeasurementItemInputType.日付 -> parsed("2026-06-15") { LocalDate.parse(value) }
            MeasurementItemInputType.日時 -> parsed("2026-06-15T09:00:00+09:00") { OffsetDateTime.parse(value) }
            MeasurementItemInputType.時刻 -> parsed("09:00") { LocalTime.parse(value) }
            MeasurementItemInputType.単一選択 -> if (optionsOf(item).any { it.label == value }) value else wrong("は選択肢から選んでください")
            MeasurementItemInputType.複数選択 -> {
                val chosen = value.lines().map { it.trim() }.distinct()
                if (optionsOf(item).map { it.label }.containsAll(chosen)) chosen.joinToString("\n") else wrong("は選択肢から選んでください")
            }
            MeasurementItemInputType.ファイル ->
                if (value.toLongOrNull()?.let(PatientFileTable::find)?.patientId == patientId) value else wrong("には、この患者のファイルを選んでください")
            MeasurementItemInputType.合計 -> null
        }
    }

    companion object {
        private val OUT_OF_RANGE = mapOf("Hi" to MeasurementValueAbnormalFlag.H, "Lo" to MeasurementValueAbnormalFlag.L)
        private val NUMBER = Regex("-?[0-9]{1,8}(\\.[0-9]+)?")

        fun MeasurementItem.isAbolishedOn(date: LocalDate) = abolishedOn != null && abolishedOn <= date

        fun of(categoryId: Long): MeasurementForm {
            MeasurementCategoryTable.get(categoryId)
            return of(listOf(categoryId)).getValue(categoryId)
        }

        fun of(categoryIds: List<Long>): Map<Long, MeasurementForm> {
            val items = MeasurementItemTable.list { MeasurementItemTable.measurementCategoryId inList categoryIds }
            val ids = items.map { it.id }
            val options = MeasurementItemOptionTable.list { MeasurementItemOptionTable.measurementItemId inList ids }.groupBy { it.measurementItemId }
            val ranges = NormalRangeTable.list { NormalRangeTable.measurementItemId inList ids }.groupBy { it.measurementItemId }
            val byCategory = items.groupBy { it.measurementCategoryId }
            return categoryIds.associateWith { MeasurementForm(byCategory[it].orEmpty(), options, ranges) }
        }
    }
}

object Measurements {
    private val AGE_GROUPS = listOf(NormalRangeAgeGroup.成人, NormalRangeAgeGroup.学童, NormalRangeAgeGroup.幼児, NormalRangeAgeGroup.乳児)
    const val VITALS = "バイタルサイン"
    private const val GLUCOSE = "血糖"
    const val ADL = "ADL と医療区分"

    /** 初めの正常範囲は、どの日の記録にも使う */
    private val INITIALLY: LocalDate = LocalDate.of(1900, 1, 1)
    private val EDITED_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    /** 医療機関を登録したときに作る標準分類。正常範囲の初期値は BR-066 による */
    fun addStandard() {
        /** [ranges] は、成人、学童、幼児、乳児の順 */
        fun number(name: String, unit: String, vararg ranges: Pair<String?, String?>, places: Int = 0) = MeasurementItemInput(
            name = name, inputType = MeasurementItemInputType.数字, unit = unit, decimalPlaces = places,
            normalRanges = AGE_GROUPS.zip(ranges).map { (group, range) -> NormalRangeInput(group, range.first?.toBigDecimal(), range.second?.toBigDecimal()) },
        )
        fun grade(name: String) =
            MeasurementItemInput(name = name, inputType = MeasurementItemInputType.単一選択, options = (1..3).map { MeasurementOptionInput("$it") })
        val vitals = listOf(
            number("体温", "℃", "35.8" to "37.2", "35.6" to "37.3", "35.8" to "37.5", "36.3" to "37.5", places = 1),
            number("収縮期血圧", "mmHg", "80" to "140", "70" to "120", "70" to "110", "70" to "110"),
            number("拡張期血圧", "mmHg", null to "100"),
            number("脈拍", "回/分", "50" to "100", "60" to "110", "80" to "130", "100" to "150"),
            number("呼吸", "回/分", "12" to "20", "12" to "22", "25" to "40", "35" to "50"),
            number("SpO2", "%", "92" to null, "92" to null, "92" to null, "92" to null),
            // 食事の前か後かで範囲が変わるので、正常範囲を持たない（BR-251）
            number(GLUCOSE, "mg/dL"),
        )
        listOf(VITALS to vitals, ADL to listOf(grade("ADL 区分"), grade("医療区分"), grade(CareEvaluations.CONDITION), grade(CareEvaluations.TREATMENT))).forEachIndexed { i, (name, items) ->
            val category = MeasurementCategoryTable.add(MeasurementCategory(0, institutionId(), name, true, i + 1))
            items.forEach { addItem(category.id, it, INITIALLY, acceptsOutOfRange = it.name == GLUCOSE) }
        }
    }

    fun addItem(categoryId: Long, input: MeasurementItemInput, rangesFrom: LocalDate = AppClock.today(), acceptsOutOfRange: Boolean = false): MeasurementItem {
        val isChoice = input.inputType == MeasurementItemInputType.単一選択 || input.inputType == MeasurementItemInputType.複数選択
        val labels = input.options.map { it.label.trim() }
        validate {
            check(input.name.isNotBlank()) { "項目名を入力してください" }
            check(isChoice == input.options.isNotEmpty()) { if (isChoice) "選択肢を入力してください" else "選択肢は、単一選択と複数選択にだけ付けられます" }
            check(labels.none { it.isBlank() || '\n' in it } && labels.distinct().size == labels.size) { "選択肢の表示が空か、重なっています" }
            check((input.inputType == MeasurementItemInputType.合計) == (input.aggregateMethod != null)) { "合計の方法は、合計の項目にだけ、必ず入れてください" }
        }
        val item = MeasurementItemTable.add(
            MeasurementItem(
                0, categoryId, input.section?.trim()?.ifBlank { null }, input.name.trim(), input.inputType, input.unit, input.description, input.decimalPlaces,
                acceptsOutOfRange, input.aggregateMethod, input.isVisibleByDefault, input.isRequired,
            ),
        )
        MeasurementItemOptionTable.addAll(input.options.map { MeasurementItemOption(0, item.id, it.label.trim(), it.score) })
        if (input.normalRanges.isNotEmpty()) setRanges(item, input.normalRanges, rangesFrom)
        return item
    }

    /** 適用日から新しい範囲を使う。それまでの範囲は前日で終わる */
    fun setRanges(item: MeasurementItem, inputs: List<NormalRangeInput>, from: LocalDate) {
        val current = NormalRangeTable.list { NormalRangeTable.measurementItemId eq item.id }.filter { it.validTo == null }
        validate {
            check(item.inputType == MeasurementItemInputType.数字 || item.inputType == MeasurementItemInputType.合計) { "正常範囲は、数字と合計の項目にだけ付けられます" }
            check(inputs.distinctBy { it.ageGroup }.size == inputs.size) { "同じ年齢区分が二つ以上あります" }
            for (range in inputs) {
                check(range.lowerLimit != null || range.upperLimit != null) { "${range.ageGroup}の下限か上限を入力してください" }
                check(range.lowerLimit == null || range.upperLimit == null || range.lowerLimit <= range.upperLimit) { "${range.ageGroup}の下限が上限より大きくなっています" }
                check(listOfNotNull(range.lowerLimit, range.upperLimit).all { it.stripTrailingZeros().scale() <= 2 }) { "正常範囲は小数 2 桁までにしてください" }
            }
            check(current.none { it.validFrom >= from }) { "適用日は、いまの範囲の開始日より後にしてください" }
        }
        current.forEach { NormalRangeTable.overwrite(it.copy(validTo = from.minusDays(1))) }
        NormalRangeTable.addAll(inputs.map { NormalRange(0, item.id, it.ageGroup, it.lowerLimit, it.upperLimit, from) })
    }

    /** 初期状態を、患者ごとの決定で置き換える */
    fun visibility(patientIds: Collection<Long>, items: List<MeasurementItem>): (Long, MeasurementItem) -> Boolean {
        val chosen = PatientMeasurementItemVisibilityTable.list {
            (PatientMeasurementItemVisibilityTable.patientId inList patientIds) and (PatientMeasurementItemVisibilityTable.measurementItemId inList items.map { it.id })
        }.associate { (it.patientId to it.measurementItemId) to it.isVisible }
        return { patientId, item -> chosen[patientId to item.id] ?: item.isVisibleByDefault }
    }

    fun sheets(patients: List<Patient>, categoryId: Long): List<MeasurementSheet> {
        val form = MeasurementForm.of(categoryId)
        val isVisible = visibility(patients.map { it.id }, form.items)
        val today = AppClock.today()
        val usable = with(MeasurementForm) { form.items.filterNot { it.isAbolishedOn(today) } }
        return patients.map { patient ->
            MeasurementSheet(patient, usable.map { MeasurementSheetItem(it, form.optionsOf(it), isVisible(patient.id, it), form.latestRange(it, patient)) })
        }
    }

    fun save(categoryId: Long, rows: List<WardMeasurementRow>, isBulk: Boolean = false): List<MeasurementView> {
        val form = MeasurementForm.of(categoryId)
        val patients = PatientTable.getAll(rows.map { it.patientId }).associateBy { it.id }
        val isVisible = visibility(patients.keys, form.items)
        val now = AppClock.now()
        val judged = mutableListOf<Pair<WardMeasurementRow, List<MeasurementValue>>>()
        validate {
            check(rows.isNotEmpty()) { "値を一つ以上入力してください" }
            for (row in rows) {
                val patient = patients.getValue(row.patientId)
                val problems = Problems()
                problems.check(row.recordedAt?.isAfter(now) != true) { "まだ来ていない日時は記録できません" }
                val hidden = form.items.filterNot { isVisible(patient.id, it) }.map { it.id }.toSet()
                judged += row to form.judge(problems, patient, row.recordedAt ?: now, row.values, hidden, isBulk = isBulk)
                problems.forEachReason { reason, rule -> add(if (rows.size == 1) reason else "患者番号 ${patient.patientNumber}：$reason", rule) }
            }
        }
        val records = judged.map { (row, values) ->
            val record = MeasurementRecordTable.add(MeasurementRecord(0, row.patientId, categoryId, row.recordedAt ?: now, actor().staffId, isDeleted = false))
            MeasurementValueTable.addAll(values.map { it.copy(measurementRecordId = record.id) })
            record
        }
        notifyBilling(records)
        return view(records)
    }

    private fun lockExisting(id: Long): MeasurementRecord =
        MeasurementRecordTable.lock(id).also { if (it.isDeleted) reject("この記録は削除済です") }

    private fun valuesOf(recordId: Long) = MeasurementValueTable.list { MeasurementValueTable.measurementRecordId eq recordId }

    /** A5：直す前の内容を履歴に残し、直した後の記録日時の年齢と正常範囲で判定し直す（BR-235、BR-236） */
    fun update(id: Long, inputs: List<MeasurementValueInput>, recordedAt: OffsetDateTime?): MeasurementView {
        val record = lockExisting(id)
        val at = recordedAt ?: record.recordedAt
        val patient = PatientTable.get(record.patientId)
        val form = MeasurementForm.of(record.measurementCategoryId)
        val old = valuesOf(id)
        val isVisible = visibility(listOf(patient.id), form.items)
        lateinit var values: List<MeasurementValue>
        validate {
            check(!at.isAfter(AppClock.now())) { "まだ来ていない日時は記録できません" }
            values = form.judge(this, patient, at, inputs, form.items.filterNot { isVisible(patient.id, it) }.map { it.id }.toSet(), old)
        }
        fun contents(list: List<MeasurementValue>) = list.map { Triple(it.measurementItemId, it.value, it.memo) }.toSet()
        if (at.isEqual(record.recordedAt) && contents(values) == contents(old)) return view(listOf(record)).single()
        addRevision(record, form, old)
        old.forEach { MeasurementValueTable.remove(it.id) }
        MeasurementValueTable.addAll(values.map { it.copy(measurementRecordId = id) })
        val saved = MeasurementRecordTable.save(record.copy(recordedAt = at, updatedBy = actor().staffId, updatedAt = AppClock.now()))
        notifyBilling(listOf(record, saved), Topic.入院の記録の変更)
        return view(listOf(saved)).single()
    }

    /** A6：値も履歴も消さずに残し、カレンダーと一覧に出さない */
    fun delete(id: Long): MeasurementView {
        val record = lockExisting(id)
        val saved = MeasurementRecordTable.save(record.copy(isDeleted = true, updatedBy = actor().staffId, updatedAt = AppClock.now()))
        notifyBilling(listOf(saved), Topic.入院の記録の変更)
        return view(listOf(saved)).single()
    }

    private fun addRevision(record: MeasurementRecord, form: MeasurementForm, values: List<MeasurementValue>) {
        val names = form.items.associate { it.id to it.name }
        val lines = values.sortedBy { it.measurementItemId }.map { v ->
            "${names[v.measurementItemId]}：${v.value.replace("\n", "、")}${v.abnormalFlag?.let { " $it" }.orEmpty()}${v.memo?.let { "（$it）" }.orEmpty()}"
        }
        val content = listOf("記録日時：${record.recordedAt.atZoneSameInstant(JST).format(EDITED_AT)}") + lines
        MeasurementRecordRevisionTable.add(MeasurementRecordRevision(0, record.id, actor().staffId, AppClock.now(), content.joinToString("\n")))
    }

    fun revisions(recordId: Long): List<MeasurementRevisionView> {
        MeasurementRecordTable.get(recordId)
        val revisions = MeasurementRecordRevisionTable.list { MeasurementRecordRevisionTable.measurementRecordId eq recordId }.sortedByDescending { it.id }
        val staff = StaffTable.listByIds(revisions.map { it.editedBy })
        return revisions.map { MeasurementRevisionView(it, staff.getValue(it.editedBy).name) }
    }

    /** BR-068：ADL と医療区分の評価は、入院料に関わる */
    private fun notifyBilling(records: List<MeasurementRecord>, vararg more: Topic) {
        val category = MeasurementCategoryTable.get(records.first().measurementCategoryId)
        if (!category.isStandard || category.name != ADL) return
        val stays = HospitalizationTable.list { HospitalizationTable.patientId inList records.map { it.patientId } }.groupBy { it.patientId }
        records.mapNotNull { record -> stays[record.patientId].orEmpty().firstOrNull { Hospitalizations.isStayingOn(it, record.recordedAt.toJstDate()) }?.id }
            .distinct().forEach { stayId -> (listOf(Topic.入院の内容変更) + more).forEach { enqueue(it, stayId) } }
    }

    fun view(records: List<MeasurementRecord>): List<MeasurementView> {
        val values = MeasurementValueTable.list { MeasurementValueTable.measurementRecordId inList records.map { it.id } }.groupBy { it.measurementRecordId }
        val staff = StaffTable.listByIds(records.flatMap { listOfNotNull(it.recordedBy, it.updatedBy) })
        return records.map { record ->
            MeasurementView(record, staff.getValue(record.recordedBy).name, values[record.id].orEmpty().sortedBy { it.measurementItemId }, record.updatedBy?.let(staff::getValue)?.name)
        }
    }
}

/** 入院料に関わる評価（BR-068） */
object CareEvaluations {
    const val TOTAL = "医療区分"

    /** 療養病棟入院基本料で見る、二つの医療区分 */
    const val CONDITION = "医療区分（疾患・状態）"
    const val TREATMENT = "医療区分（処置等）"

    /** その日までの、この入院でいちばん新しい評価。項目名から、選んだ区分へ */
    fun on(stay: Hospitalization, date: LocalDate): Map<String, String> {
        val category = MeasurementCategoryTable.list { (MeasurementCategoryTable.name eq Measurements.ADL) and (MeasurementCategoryTable.isStandard eq true) }.firstOrNull() ?: return emptyMap()
        val record = MeasurementRecordTable.newest(MeasurementRecordTable.recordedAt, 1) {
            (MeasurementRecordTable.patientId eq stay.patientId) and (MeasurementRecordTable.measurementCategoryId eq category.id) and (MeasurementRecordTable.isDeleted eq false) and
                (MeasurementRecordTable.recordedAt greaterEq stay.admittedOn!!.atJst()) and (MeasurementRecordTable.recordedAt less date.plusDays(1).atJst())
        }.singleOrNull()
        val values = record?.let { MeasurementValueTable.list { MeasurementValueTable.measurementRecordId eq it.id } }.orEmpty()
        val items = MeasurementItemTable.listByIds(values.map { it.measurementItemId })
        val evaluated = values.associate { items.getValue(it.measurementItemId).name to it.value }
        // 評価の記録がなければ、期間で登録した医療区分を使う
        val registered = MedicalCategories.of(stay.id).firstOrNull { date in Period(it.startDate, it.endDate) }?.let { mapOf("医療区分" to it.medicalCategory.toString()) }.orEmpty()
        return withParts(registered + evaluated)
    }

    /** 全体の医療区分は、二つの区分の高いほうになる。全体と片方から決まる分は、補う（BR-522） */
    private fun withParts(values: Map<String, String>): Map<String, String> {
        val total = values[TOTAL]
        val (condition, treatment) = values[CONDITION] to values[TREATMENT]
        fun other(known: String?): String? = total?.takeIf { it == LOWEST || (known != null && known < it) }
        return values + listOfNotNull(
            (TOTAL to (total ?: if (condition != null && treatment != null) maxOf(condition, treatment) else null)).known(),
            (CONDITION to (condition ?: other(treatment))).known(), (TREATMENT to (treatment ?: other(condition))).known(),
        )
    }

    private fun Pair<String, String?>.known(): Pair<String, String>? = second?.let { first to it }

    private const val LOWEST = "1"
}

object MedicalCategories {
    fun of(hospitalizationId: Long) =
        HospitalizationMedicalCategoryTable.list { HospitalizationMedicalCategoryTable.hospitalizationId eq hospitalizationId }.sortedBy { it.startDate }

    fun save(id: Long, hospitalizationId: Long, input: MedicalCategoryInput): HospitalizationMedicalCategory {
        val hospitalization = Hospitalizations.requireStaying(hospitalizationId)
        val period = Period(input.startDate, input.endDate)
        validate {
            check(input.targetCategory.isNotBlank()) { "対象区分を入力してください" }
            check(input.medicalCategory in 1..3) { "医療区分は 1～3 で入力してください" }
            check(period.isOrdered) { "終了日が開始日より前です" }
            check(hospitalization.admittedOn == null || input.startDate >= hospitalization.admittedOn) { "開始日が入院日より前です" }
            check(of(hospitalizationId).none { it.id != id && Period(it.startDate, it.endDate).overlaps(period) }) { "ほかの医療区分と期間が重なります" }
        }
        val record = HospitalizationMedicalCategory(id, hospitalizationId, input.targetCategory.trim(), input.medicalCategory, input.startDate, input.endDate)
        enqueue(Topic.入院の内容変更, hospitalizationId)
        return if (id == 0L) HospitalizationMedicalCategoryTable.add(record) else HospitalizationMedicalCategoryTable.save(record)
    }
}

class MeasurementQuery : Query {
    @GraphQLDescription("UC-030：数値と評価の分類、項目、選択肢、最新の正常範囲")
    fun measurementCategories(): List<MeasurementCategoryView> {
        val categories = MeasurementCategoryTable.listAll().sortedWith(compareBy({ it.sortOrder }, { it.id }))
        val forms = MeasurementForm.of(categories.map { it.id })
        return categories.map { MeasurementCategoryView(it, forms.getValue(it.id).view()) }
    }

    @GraphQLDescription("UC-030：1 人の患者の入力画面。廃止した項目は含まない")
    fun measurementSheet(patientId: Long, measurementCategoryId: Long): MeasurementSheet =
        Measurements.sheets(listOf(PatientTable.get(patientId)), measurementCategoryId).single()

    @GraphQLDescription("UC-030 A1：病棟の一括入力の画面。いま病棟にいる患者を、病室の順に返す")
    fun wardMeasurementSheets(wardId: Long, measurementCategoryId: Long): List<MeasurementSheet> {
        val wards = WardCatalog.sameWardIds(wardId)
        val stays = Hospitalizations.view(HospitalizationTable.list { HospitalizationTable.status inList Hospitalizations.STAYING }).filter { it.ward?.id in wards }
        return Measurements.sheets(stays.sortedWith(compareBy({ it.room?.name.orEmpty() }, { it.patient.patientNumber })).map { it.patient }, measurementCategoryId)
    }

    @GraphQLDescription("UC-030：カレンダーと一覧に出す記録。記録日時の順。一度に 1 年分まで")
    fun measurements(patientId: Long, from: LocalDate, to: LocalDate, measurementCategoryId: Long? = null): List<MeasurementView> {
        PatientTable.get(patientId)
        validate {
            check(from <= to) { "終了日が開始日より前です" }
            check(to <= from.plusYears(1)) { "期間は 1 年以内にしてください" }
        }
        val records = MeasurementRecordTable.list {
            listOfNotNull(
                MeasurementRecordTable.patientId eq patientId, MeasurementRecordTable.isDeleted eq false, MeasurementRecordTable.recordedAt greaterEq from.atJst(),
                MeasurementRecordTable.recordedAt less to.plusDays(1).atJst(), measurementCategoryId?.let { MeasurementRecordTable.measurementCategoryId eq it },
            ).compoundAnd()
        }
        return Measurements.view(records.sortedWith(compareBy({ it.recordedAt }, { it.id })))
    }

    @GraphQLDescription("UC-030 A5：記録の変更履歴。新しい順。削除した記録のものも見られる（BR-235）")
    fun measurementRevisions(measurementRecordId: Long): List<MeasurementRevisionView> = Measurements.revisions(measurementRecordId)

    @GraphQLDescription("UC-030 A4：入院の医療区分")
    fun medicalCategories(hospitalizationId: Long): List<HospitalizationMedicalCategory> {
        HospitalizationTable.get(hospitalizationId)
        return MedicalCategories.of(hospitalizationId)
    }
}

class MeasurementMutation : Mutation {
    @GraphQLDescription("UC-030 A2：独自の分類を作る")
    fun registerMeasurementCategory(name: String, sortOrder: Int): MeasurementCategory {
        requirePermission(MASTER_EDIT)
        if (name.isBlank()) reject("分類の名称を入力してください")
        if (MeasurementCategoryTable.exists { MeasurementCategoryTable.name eq name.trim() }) reject("同じ名称の分類があります")
        return MeasurementCategoryTable.add(MeasurementCategory(0, institutionId(), name.trim(), false, sortOrder))
    }

    @GraphQLDescription("UC-030 A2：分類に項目を足す")
    fun registerMeasurementItem(measurementCategoryId: Long, input: MeasurementItemInput): MeasurementItem {
        requirePermission(MASTER_EDIT)
        MeasurementCategoryTable.get(measurementCategoryId)
        return Measurements.addItem(measurementCategoryId, input)
    }

    @GraphQLDescription("UC-030 A2：項目の名称や説明を直す")
    fun updateMeasurementItem(id: Long, input: MeasurementItemChangeInput): MeasurementItem {
        requirePermission(MASTER_EDIT)
        val item = MeasurementItemTable.lock(id)
        if (item.abolishedOn != null) reject("廃止した項目は変更できません", "BR-070")
        if (input.name.isBlank()) reject("項目名を入力してください")
        return MeasurementItemTable.save(
            item.copy(
                section = input.section?.trim()?.ifBlank { null }, name = input.name.trim(), description = input.description,
                isVisibleByDefault = input.isVisibleByDefault, isRequired = input.isRequired,
            ),
        )
    }

    @GraphQLDescription("UC-030 A2：正常範囲を変える。適用日より前の記録の判定は変わらない（BR-071）")
    fun changeNormalRanges(measurementItemId: Long, effectiveFrom: LocalDate, ranges: List<NormalRangeInput>): List<NormalRange> {
        requirePermission(MASTER_EDIT)
        Measurements.setRanges(MeasurementItemTable.lock(measurementItemId), ranges, effectiveFrom)
        return NormalRangeTable.list { NormalRangeTable.measurementItemId eq measurementItemId }.filter { it.validTo == null }
    }

    @GraphQLDescription("UC-030 A3：項目を廃止する。今日から入力できなくなり、過去の値は残る")
    fun abolishMeasurementItem(id: Long): MeasurementItem {
        requirePermission(MASTER_EDIT)
        val item = MeasurementItemTable.lock(id)
        if (item.abolishedOn != null) reject("この項目は、廃止済みです")
        return MeasurementItemTable.save(item.copy(abolishedOn = AppClock.today()))
    }

    @GraphQLDescription("UC-030 A2：患者ごとに、項目を表示するかどうかを決める")
    fun setMeasurementItemVisibility(patientId: Long, measurementItemId: Long, isVisible: Boolean): PatientMeasurementItemVisibility {
        PatientTable.lock(patientId)
        MeasurementItemTable.get(measurementItemId)
        val old = PatientMeasurementItemVisibilityTable.list {
            (PatientMeasurementItemVisibilityTable.patientId eq patientId) and (PatientMeasurementItemVisibilityTable.measurementItemId eq measurementItemId)
        }.singleOrNull() ?: return PatientMeasurementItemVisibilityTable.add(PatientMeasurementItemVisibility(0, patientId, measurementItemId, isVisible))
        return PatientMeasurementItemVisibilityTable.save(old.copy(isVisible = isVisible))
    }

    @GraphQLDescription("UC-030：1 人の患者の数値と評価を記録する")
    fun saveMeasurement(patientId: Long, input: MeasurementInput): MeasurementView =
        Measurements.save(input.measurementCategoryId, listOf(WardMeasurementRow(patientId, input.recordedAt, input.values))).single()

    @GraphQLDescription("UC-030 A1：何人分もまとめて記録する。一つでも誤りがあれば、何も登録しない")
    fun saveWardMeasurements(measurementCategoryId: Long, rows: List<WardMeasurementRow>): List<MeasurementView> =
        Measurements.save(measurementCategoryId, rows, isBulk = true)

    @GraphQLDescription("UC-030 A5：記録した値、備考、記録日時を直す。記録日時を省けば変えない。廃止した項目の値は変えられない（BR-070）")
    fun updateMeasurement(id: Long, values: List<MeasurementValueInput>, recordedAt: OffsetDateTime? = null): MeasurementView = Measurements.update(id, values, recordedAt)

    @GraphQLDescription("UC-030 A6：間違えて登録した記録を削除する。履歴は残る")
    fun deleteMeasurement(id: Long): MeasurementView = Measurements.delete(id)

    @GraphQLDescription("UC-030 A4：医療区分を登録する")
    fun registerMedicalCategory(hospitalizationId: Long, input: MedicalCategoryInput): HospitalizationMedicalCategory =
        MedicalCategories.save(0, hospitalizationId, input)

    @GraphQLDescription("UC-030 A4：医療区分を直す")
    fun updateMedicalCategory(id: Long, input: MedicalCategoryInput): HospitalizationMedicalCategory =
        MedicalCategories.save(id, HospitalizationMedicalCategoryTable.lock(id).hospitalizationId, input)
}
