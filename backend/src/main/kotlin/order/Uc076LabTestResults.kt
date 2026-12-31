package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Csv
import com.sunlightjetrans.kurasecon.medi.common.CsvRejection
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientSex
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.core.notInList
import org.jetbrains.exposed.v1.jdbc.select

data class LabTestResultInput(
    @GraphQLDescription("結果の項目。親項目には入れない（BR-241）") val labTestId: Long,
    @GraphQLDescription("値。まだ出ていなければ空にする（A3）") val value: String? = null,
    val comment: String? = null,
)

@GraphQLDescription("患者の性別に合う、最新の項目の基準値（BR-243）")
data class LabTestRange(val lowerLimit: BigDecimal?, val upperLimit: BigDecimal?)

data class LabTestResultEntry(
    val labTest: LabTestMaster,
    @GraphQLDescription("結果の分類。なければ「未分類」") val category: String,
    @GraphQLDescription("登録していなければ空") val range: LabTestRange?,
    @GraphQLDescription("いまの結果") val result: LabTestResult?,
    @GraphQLDescription("「結果待ち」か（A3）") val isWaiting: Boolean,
    val enteredByName: String?,
)

@GraphQLDescription("1 件の検体検査のオーダーの、結果の項目。分類と表示順に並ぶ（BR-242）")
data class LabTestResultSheet(val order: Order, val entries: List<LabTestResultEntry>)

@GraphQLDescription("1 日の結果。同じ日に二つのオーダーがあれば、二つになる")
data class LabTestResultCell(
    val orderId: Long,
    @GraphQLDescription("検査した日") val testedOn: LocalDate,
    val result: LabTestResult?,
    val isWaiting: Boolean,
    val enteredByName: String?,
)

@GraphQLDescription("結果の 1 行。検査機関と検査コードが同じ項目は、作り直した後でも同じ行になる（BR-242）")
data class LabTestResultRow(@GraphQLDescription("最新の項目") val labTest: LabTestMaster, val range: LabTestRange?, @GraphQLDescription("検査した日の順") val cells: List<LabTestResultCell>)

data class LabTestResultCategory(val name: String, val rows: List<LabTestResultRow>)

data class LabTestResultHistoryEntry(val result: LabTestResult, val enteredByName: String)

@GraphQLDescription("取り込みで対応した行。登録する前に確かめる（A1）")
data class LabTestImportRow(val line: Int, val orderId: Long, val labTestName: String, val value: String, val abnormalFlag: LabTestResultAbnormalFlag?)

data class LabTestImportResult(val accepted: List<LabTestImportRow>, @GraphQLDescription("オーダーと対応しない行など（A2）") val rejected: List<CsvRejection>)

object LabTestResults {
    const val UNCATEGORIZED = "未分類"
    private const val ORDER_NUMBER = "オーダー番号"
    private const val TEST_CODE = "検査コード"
    private const val VALUE = "値"
    private const val VALUE_LENGTH = 100
    private const val COMMENT = "コメント"
    private val NUMBER = Regex("[+-]?[0-9]{1,15}(\\.[0-9]+)?")

    /** 一つのオーダーの項目と、その結果を入れる項目 */
    private class Slot(val order: Order, val item: LabTestOrderItem, val test: LabTestMaster, val result: LabTestResult?) {
        val isWaiting get() = result == null && order.status == OrderStatus.有効
    }

    /** BR-242：検査機関と検査コードが同じ項目は、同じものとみなす */
    private fun keyOf(test: LabTestMaster): Any = test.testCode?.let { listOf(test.laboratoryName, it) } ?: test.id

    private fun categoryOf(test: LabTestMaster) = test.resultCategory ?: UNCATEGORIZED

    /** BR-241：子項目があれば子項目だけに、なければその項目に結果を入れる。子項目は、検査した日に有効なもの */
    private fun slots(orders: List<Order>): List<Slot> {
        val byOrder = orders.associateBy { it.id }
        val items = LabTestOrderItemTable.list { LabTestOrderItemTable.orderId inList byOrder.keys }
        val ordered = LabTestMasterTable.listByIds(items.map { it.labTestMasterId })
        val children = LabTestMasterTable.list { LabTestMasterTable.parentTestId inList ordered.keys }.groupBy { it.parentTestId }
        val results = LabTestResultTable.list { (LabTestResultTable.labTestOrderItemId inList items.map { it.id }) and LabTestResultTable.replacedAt.isNull() }
            .associateBy { it.labTestOrderItemId to it.labTestMasterId }
        return items.flatMap { item ->
            val order = byOrder.getValue(item.orderId)
            val test = ordered.getValue(item.labTestMasterId)
            val family = children[test.id].orEmpty()
            val date = order.startDate
            val targets = if (family.isEmpty()) listOf(test) else family.filter { child ->
                (item.id to child.id) in results || date == null || ((child.validFrom == null || child.validFrom <= date) && (child.validTo == null || child.validTo >= date))
            }
            targets.map { Slot(order, item, it, results[item.id to it.id]) }
        }.distinctBy { it.order.id to it.test.id }
    }

    /** 同じ項目の中で、今日までに始まった最も新しいもの */
    private fun latestOf(tests: Collection<LabTestMaster>): Map<Any, LabTestMaster> {
        val codes = tests.mapNotNull { it.testCode }.toSet()
        val related = if (codes.isEmpty()) tests else (tests + LabTestMasterTable.list { LabTestMasterTable.testCode inList codes }).distinctBy { it.id }
        val today = AppClock.today()
        return related.groupBy(::keyOf).mapValues { (_, versions) ->
            versions.maxWith(compareBy({ it.validFrom == null || it.validFrom <= today }, { it.validFrom ?: LocalDate.MIN }, { it.id }))
        }
    }

    private fun limitsFor(test: LabTestMaster, sex: PatientSex): LabTestRange? = when (sex) {
        PatientSex.男 -> LabTestRange(test.maleLowerLimit, test.maleUpperLimit)
        PatientSex.女 -> LabTestRange(test.femaleLowerLimit, test.femaleUpperLimit)
        PatientSex.不明 -> null
    }?.takeIf { it.lowerLimit != null || it.upperLimit != null }

    /** BR-243：検査した日の項目の基準値で判定する。数字でない値と、基準値のない項目は判定しない */
    private fun flag(test: LabTestMaster, value: String, sex: PatientSex): LabTestResultAbnormalFlag? {
        val number = value.takeIf(NUMBER::matches)?.toBigDecimal() ?: return null
        val range = limitsFor(test, sex) ?: return null
        return when {
            range.upperLimit != null && number > range.upperLimit -> LabTestResultAbnormalFlag.H
            range.lowerLimit != null && number < range.lowerLimit -> LabTestResultAbnormalFlag.L
            else -> null
        }
    }

    /** 分類の順は、その中で最も小さい表示順による。分類のない項目は最後にする */
    private fun <T> arrange(rows: List<T>, testOf: (T) -> LabTestMaster): List<Pair<String, List<T>>> {
        fun orderOf(row: T) = testOf(row).sortOrder ?: Int.MAX_VALUE
        return rows.groupBy { categoryOf(testOf(it)) }.toList()
            .sortedWith(compareBy({ it.first == UNCATEGORIZED }, { it.second.minOf(::orderOf) }, { it.first }))
            .map { (name, list) -> name to list.sortedWith(compareBy({ orderOf(it) }, { testOf(it).name }, { testOf(it).id })) }
    }

    fun sheet(orderId: Long): LabTestResultSheet {
        val order = OrderTable.get(orderId)
        requireLabTest(order)
        return sheetOf(order, slots(listOf(order)))
    }

    private fun sheetOf(order: Order, slots: List<Slot>): LabTestResultSheet {
        val sex = PatientTable.get(order.patientId).sex
        val latest = latestOf(slots.map { it.test })
        val staff = StaffTable.listByIds(slots.mapNotNull { it.result?.enteredBy })
        val entries = arrange(slots) { it.test }.flatMap { (category, list) ->
            list.map { LabTestResultEntry(it.test, category, limitsFor(latest.getValue(keyOf(it.test)), sex), it.result, it.isWaiting, it.result?.let { r -> staff.getValue(r.enteredBy).name }) }
        }
        return LabTestResultSheet(order, entries)
    }

    private fun requireLabTest(order: Order) {
        if (order.kind != OrderKind.検体検査) reject("検体検査のオーダーを選んでください")
    }

    private fun lockForEntry(orderId: Long): Order {
        val order = OrderTable.lock(orderId)
        requireLabTest(order)
        if (order.status != OrderStatus.有効) reject("結果を入れられるのは、「有効」のオーダーだけです。いまは「${order.status}」です")
        return order
    }

    /** 小数点以下の桁数が決まっていれば、その桁数にそろえる */
    private fun normalize(test: LabTestMaster, value: String, problems: Problems): String {
        problems.check(value.length <= VALUE_LENGTH) { "「${test.name}」の値は $VALUE_LENGTH 文字までで入力してください" }
        val places = test.decimalPlaces ?: return value
        val number = value.takeIf(NUMBER::matches)?.toBigDecimal() ?: return value
        if (number.stripTrailingZeros().scale() > places) {
            problems.add("「${test.name}」は${if (places == 0) "整数" else "小数 $places 桁まで"}で入力してください")
            return value
        }
        return number.setScale(places).toPlainString()
    }

    /** 変わっていれば、前の結果を残して新しい行を足す（BR-245） */
    private fun save(slot: Slot, value: String, comment: String?, source: LabTestResultSource, sex: PatientSex): LabTestResult {
        val old = slot.result
        if (old != null && old.value == value && old.comment == comment) return old
        val now = AppClock.now()
        if (old != null) LabTestResultTable.overwrite(old.copy(replacedAt = now))
        return LabTestResultTable.add(LabTestResult(0, slot.item.id, slot.test.id, value, flag(slot.test, value, sex), comment, source, actor().staffId, now))
    }

    fun enter(orderId: Long, inputs: List<LabTestResultInput>): LabTestResultSheet {
        val order = lockForEntry(orderId)
        val sex = PatientTable.get(order.patientId).sex
        val slots = slots(listOf(order)).associateBy { it.test.id }
        val ordered = LabTestOrderItemTable.list { LabTestOrderItemTable.orderId eq orderId }.map { it.labTestMasterId }.toSet()
        val entered = mutableListOf<Triple<Slot, String, String?>>()
        validate {
            check(inputs.isNotEmpty()) { "結果を入力してください" }
            check(inputs.distinctBy { it.labTestId }.size == inputs.size) { "同じ項目を二度入力しています" }
            for (input in inputs) {
                val slot = slots[input.labTestId]
                val value = input.value?.trim().orEmpty()
                val comment = input.comment?.trim()?.ifEmpty { null }
                when {
                    slot == null && input.labTestId in ordered -> add("親項目には結果を入れられません。子項目ごとに入れてください", "BR-241")
                    slot == null -> add("このオーダーにない項目が入っています")
                    value.isEmpty() -> {
                        check(slot.result == null) { "「${slot.test.name}」の結果は登録済みなので、空にはできません" }
                        check(comment == null) { "「${slot.test.name}」のコメントは、値と一緒に入力してください" }
                    }
                    else -> entered += Triple(slot, normalize(slot.test, value, this), comment)
                }
            }
        }
        for ((slot, value, comment) in entered) save(slot, value, comment, LabTestResultSource.入力, sex)
        return sheet(orderId)
    }

    /** A1：オーダー番号と検査コードで対応させる。対応しない行があっても、残りは登録する（A2） */
    fun import(csv: String, isCheckOnly: Boolean): LabTestImportResult {
        class Target(val sex: PatientSex, val slots: List<Slot>)
        val targets = mutableMapOf<Long, Target>()
        val done = mutableSetOf<Pair<Long, Long>>()
        val accepted = mutableListOf<LabTestImportRow>()
        val result = Csv.import(csv, listOf(ORDER_NUMBER, TEST_CODE, VALUE, COMMENT), isCheckOnly) { row ->
            val orderId = row.required(ORDER_NUMBER).toLongOrNull()
            val code = row.required(TEST_CODE)
            val value = row.required(VALUE)
            if (code.isEmpty() || value.isEmpty()) return@import
            if (orderId == null) reject("オーダー番号は数字で入力してください")
            try {
                val target = targets.getOrPut(orderId) {
                    val order = lockForEntry(orderId)
                    Target(PatientTable.get(order.patientId).sex, slots(listOf(order)))
                }
                val slot = target.slots.filter { it.test.testCode == code }.let { found ->
                    if (found.size > 1) reject("オーダー $orderId に、検査コード「$code」の項目が二つ以上あります")
                    found.singleOrNull() ?: reject("オーダー $orderId に、検査コード「$code」の項目がありません")
                }
                if (orderId to slot.test.id in done) reject("オーダー $orderId の検査コード「$code」の行が、二つ以上あります")
                lateinit var normalized: String
                validate { normalized = normalize(slot.test, value, this) }
                val saved = save(slot, normalized, row.text(COMMENT), LabTestResultSource.取り込み, target.sex)
                done += orderId to slot.test.id
                accepted += LabTestImportRow(row.line, orderId, slot.test.name, saved.value, saved.abnormalFlag)
            } catch (e: Exception) {
                // この行を戻すと、オーダーの順番待ちの印も消えるので、次の行で取り直す
                targets.remove(orderId)
                throw e
            }
        }
        return LabTestImportResult(accepted, result.rejected)
    }

    /** 期間の中に採取した検体検査の結果。[includesWaiting] なら、結果待ちの項目も返す */
    fun table(patient: Patient, from: LocalDate, to: LocalDate, includesWaiting: Boolean): List<LabTestResultCategory> {
        val orders = OrderTable.list {
            (OrderTable.patientId eq patient.id) and (OrderTable.kind eq OrderKind.検体検査) and (OrderTable.status notInList Orders.CLOSED) and
                (OrderTable.startDate greaterEq from) and (OrderTable.startDate lessEq to)
        }
        val slots = slots(orders).filter { it.result != null || (includesWaiting && it.isWaiting) }
        val latest = latestOf(slots.map { it.test })
        val staff = StaffTable.listByIds(slots.mapNotNull { it.result?.enteredBy })
        val rows = slots.groupBy { keyOf(it.test) }.map { (key, list) ->
            val test = latest.getValue(key)
            val cells = list.sortedWith(compareBy({ it.order.startDate }, { it.order.id }))
                .map { LabTestResultCell(it.order.id, it.order.startDate!!, it.result, it.isWaiting, it.result?.let { r -> staff.getValue(r.enteredBy).name }) }
            LabTestResultRow(test, limitsFor(test, patient.sex), cells)
        }
        return arrange(rows) { it.labTest }.map { (name, list) -> LabTestResultCategory(name, list) }
    }

    /** [before] より前で、結果がある最も新しい検査の日（UC-075 A4） */
    fun latestDate(patientId: Long, before: LocalDate): LocalDate? {
        val latest = OrderTable.startDate.max()
        return OrderTable.join(LabTestOrderItemTable, JoinType.INNER, OrderTable.id, LabTestOrderItemTable.orderId)
            .join(LabTestResultTable, JoinType.INNER, LabTestOrderItemTable.id, LabTestResultTable.labTestOrderItemId)
            .select(latest).where { (OrderTable.patientId eq patientId) and (OrderTable.status notInList Orders.CLOSED) and (OrderTable.startDate less before) }.single()[latest]
    }

    fun datesOf(orderId: Long): List<LocalDate> {
        val entered = LabTestResultTable.enteredAt.max()
        return LabTestResultTable.join(LabTestOrderItemTable, JoinType.INNER, LabTestResultTable.labTestOrderItemId, LabTestOrderItemTable.id)
            .select(entered).where { LabTestOrderItemTable.orderId eq orderId }.mapNotNull { it[entered]?.toJstDate() }
    }

    fun history(orderId: Long, labTestId: Long): List<LabTestResultHistoryEntry> {
        requireLabTest(OrderTable.get(orderId))
        val items = LabTestOrderItemTable.list { LabTestOrderItemTable.orderId eq orderId }.map { it.id }
        val results = LabTestResultTable.list { (LabTestResultTable.labTestOrderItemId inList items) and (LabTestResultTable.labTestMasterId eq labTestId) }.sortedByDescending { it.id }
        val staff = StaffTable.listByIds(results.map { it.enteredBy })
        return results.map { LabTestResultHistoryEntry(it, staff.getValue(it.enteredBy).name) }
    }
}

class LabTestResultQuery : Query {
    @GraphQLDescription("UC-076 手順 2：オーダーの結果の項目。入力の画面と、オーダーから結果を開くときに使う")
    fun labTestResultSheet(orderId: Long): LabTestResultSheet = LabTestResults.sheet(orderId)

    @GraphQLDescription("UC-076 手順 8：患者の検体検査の結果。分類ごとに、項目を縦、検査した日を横に並べる。一度に 1 年分まで")
    fun labTestResults(patientId: Long, from: LocalDate, to: LocalDate): List<LabTestResultCategory> {
        val patient = PatientTable.get(patientId)
        validate {
            check(from <= to) { "終了日が開始日より前です" }
            check(to <= from.plusYears(1)) { "期間は 1 年以内にしてください" }
        }
        return LabTestResults.table(patient, from, to, includesWaiting = true)
    }

    @GraphQLDescription("UC-076 A4：1 項目の結果の履歴。新しい順（BR-245）")
    fun labTestResultHistory(orderId: Long, labTestId: Long): List<LabTestResultHistoryEntry> = LabTestResults.history(orderId, labTestId)
}

class LabTestResultMutation : Mutation {
    @GraphQLDescription("UC-076：結果を入力する。登録した結果を直すときも使う（A4）。空の項目は「結果待ち」のままになる（A3）")
    fun enterLabTestResults(orderId: Long, results: List<LabTestResultInput>): LabTestResultSheet = LabTestResults.enter(orderId, results)

    @GraphQLDescription("UC-076 A1：検査会社の CSV を取り込む。見出しは、オーダー番号、検査コード、値、コメント。isCheckOnly なら、判定した内容を示すだけで登録しない")
    fun importLabTestResults(csv: String, isCheckOnly: Boolean = false): LabTestImportResult = LabTestResults.import(csv, isCheckOnly)
}
