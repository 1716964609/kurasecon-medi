package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.max
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.jdbc.select

data class TimelineDay(
    val date: LocalDate,
    @GraphQLDescription("その日の入院。入院していなければ空") val hospitalizationId: Long?,
    @GraphQLDescription("入院何日目か") val dayNumber: Int?,
)

@GraphQLDescription("カレンダーに件数で示す文書記録")
data class TimelineDocument(val document: ClinicalDocument, @GraphQLDescription("分類。外来の記録では「外来診療録」") val typeName: String, val authorName: String)

data class TimelineValue(
    val measurementRecordId: Long,
    val recordedAt: OffsetDateTime,
    val value: String,
    @GraphQLDescription("実施した日の基準による H または L") val abnormalFlag: MeasurementValueAbnormalFlag?,
    val memo: String?,
    val recordedByName: String,
)

@GraphQLDescription("数値と評価の 1 項目。期間の中に値がある項目だけを返す")
data class TimelineMeasurement(
    val categoryName: String,
    val item: MeasurementItem,
    @GraphQLDescription("最新の正常範囲（BR-071）。生年月日がなければ空（BR-069）") val normalRange: NormalRange?,
    @GraphQLDescription("記録した日時の順") val values: List<TimelineValue>,
)

/** 1 人の患者の、期間の中の記録（UC-075）。どれも、日数や件数によらず、決まった本数の SQL で読む */
object PatientTimeline {
    private const val OUTPATIENT_RECORD = "外来診療録"

    fun days(patientId: Long, from: LocalDate, to: LocalDate): List<TimelineDay> {
        val stays = Hospitalizations.ofPatient(patientId)
        val today = AppClock.today()
        return generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map { date ->
            // 先の日は、退院の予定日までを入院中とみなす
            val stay = stays.lastOrNull { Hospitalizations.isStayingOn(it, date) && (it.dischargedOn == null || date <= maxOf(it.dischargedOn, today)) }
            TimelineDay(date, stay?.id, stay?.let { Hospitalizations.dayNumber(it, date) })
        }.toList()
    }

    fun documents(patientId: Long, from: LocalDate, to: LocalDate): List<TimelineDocument> {
        val documents = ClinicalDocumentTable.list {
            (ClinicalDocumentTable.patientId eq patientId) and (ClinicalDocumentTable.performedAt greaterEq from.atJst()) and
                (ClinicalDocumentTable.performedAt less to.plusDays(1).atJst()) and (ClinicalDocumentTable.status neq ClinicalDocumentStatus.削除済)
        }.sortedWith(compareBy({ it.performedAt }, { it.id }))
        val types = ClinicalDocumentTypeTable.listByIds(documents.mapNotNull { it.clinicalDocumentTypeId })
        val authors = StaffTable.listByIds(documents.map { it.authorId })
        return documents.map { TimelineDocument(it, it.clinicalDocumentTypeId?.let(types::getValue)?.name ?: OUTPATIENT_RECORD, authors.getValue(it.authorId).name) }
    }

    /** BR-230：この患者に非表示にした項目は出さない */
    fun measurements(patient: Patient, from: LocalDate, to: LocalDate): List<TimelineMeasurement> {
        val records = MeasurementRecordTable.list {
            (MeasurementRecordTable.patientId eq patient.id) and (MeasurementRecordTable.isDeleted eq false) and (MeasurementRecordTable.recordedAt greaterEq from.atJst()) and (MeasurementRecordTable.recordedAt less to.plusDays(1).atJst())
        }.sortedWith(compareBy({ it.recordedAt }, { it.id }))
        val views = Measurements.view(records)
        val categories = MeasurementCategoryTable.listByIds(records.map { it.measurementCategoryId }).values.sortedWith(compareBy({ it.sortOrder }, { it.id }))
        val forms = MeasurementForm.of(categories.map { it.id })
        val isVisible = Measurements.visibility(listOf(patient.id), forms.values.flatMap { it.items })
        val values = views.flatMap { view ->
            view.values.map { it.measurementItemId to TimelineValue(view.record.id, view.record.recordedAt, it.value, it.abnormalFlag, it.memo, view.recordedBy) }
        }.groupBy({ it.first }, { it.second })
        return categories.flatMap { category ->
            val form = forms.getValue(category.id)
            form.items.filter { it.id in values && isVisible(patient.id, it) }.sortedBy { it.id }
                .map { TimelineMeasurement(category.name, it, form.latestRange(it, patient), values.getValue(it.id)) }
        }
    }

    /** 分類ごとの、[before] より前で最も新しい記録の日（UC-075 A4） */
    fun latestDocuments(patientId: Long, before: LocalDate): Map<String, LocalDate> {
        val latest = ClinicalDocumentTable.performedAt.max()
        val dates = ClinicalDocumentTable.select(ClinicalDocumentTable.clinicalDocumentTypeId, latest)
            .where { (ClinicalDocumentTable.patientId eq patientId) and (ClinicalDocumentTable.performedAt less before.atJst()) and (ClinicalDocumentTable.status neq ClinicalDocumentStatus.削除済) }
            .groupBy(ClinicalDocumentTable.clinicalDocumentTypeId).associate { it[ClinicalDocumentTable.clinicalDocumentTypeId] to it[latest]!!.toJstDate() }
        val types = ClinicalDocumentTypeTable.listByIds(dates.keys.filterNotNull())
        return dates.entries.associate { (type, date) -> (type?.let(types::getValue)?.name ?: OUTPATIENT_RECORD) to date }
    }

    fun latestMeasurements(patientId: Long, before: LocalDate): Map<String, LocalDate> {
        val latest = MeasurementRecordTable.recordedAt.max()
        val dates = MeasurementRecordTable.join(MeasurementValueTable, JoinType.INNER, MeasurementRecordTable.id, MeasurementValueTable.measurementRecordId)
            .select(MeasurementValueTable.measurementItemId, latest)
            .where { (MeasurementRecordTable.patientId eq patientId) and (MeasurementRecordTable.isDeleted eq false) and (MeasurementRecordTable.recordedAt less before.atJst()) }
            .groupBy(MeasurementValueTable.measurementItemId).associate { it[MeasurementValueTable.measurementItemId] to it[latest]!!.toJstDate() }
        val items = MeasurementItemTable.list { MeasurementItemTable.id inList dates.keys }
        val isVisible = Measurements.visibility(listOf(patientId), items)
        val byCategory = items.filter { isVisible(patientId, it) }.groupBy { it.measurementCategoryId }
        return MeasurementCategoryTable.listByIds(byCategory.keys).values.associate { category -> category.name to byCategory.getValue(category.id).maxOf { dates.getValue(it.id) } }
    }
}
