package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.eq

data class InpatientRecordInput(
    val clinicalDocumentTypeId: Long,
    @GraphQLDescription("本文。テンプレートの内容から書き始めてもよい") val content: String,
    @GraphQLDescription("実施日時。空なら、いま") val performedAt: OffsetDateTime? = null,
    val format: ClinicalDocumentFormat? = null,
)

data class InpatientRecordView(
    val record: ClinicalDocument,
    val type: ClinicalDocumentType,
    val author: Staff,
    @GraphQLDescription("AI の下書きから作った記録のとき、確認した人の名前（BR-073、BR-076）") val aiConfirmedBy: String?,
)

object InpatientRecords {
    fun of(hospitalizationId: Long): List<ClinicalDocument> =
        ClinicalDocumentTable.list { ClinicalDocumentTable.hospitalizationId eq hospitalizationId }.sortedWith(compareBy({ it.performedAt }, { it.id }))

    fun view(records: List<ClinicalDocument>): List<InpatientRecordView> {
        val types = ClinicalDocumentTypeTable.listByIds(records.mapNotNull { it.clinicalDocumentTypeId })
        val authors = StaffTable.listByIds(records.map { it.authorId })
        val confirmers = AiDrafts.confirmersOf(records.map { it.id })
        return records.map { InpatientRecordView(it, types.getValue(it.clinicalDocumentTypeId!!), authors.getValue(it.authorId), confirmers[it.id]) }
    }

    fun add(hospitalization: Hospitalization, input: InpatientRecordInput): ClinicalDocument {
        val at = check(hospitalization, input)
        val saved = ClinicalDocumentTable.add(
            ClinicalDocument(
                0, hospitalization.patientId, input.clinicalDocumentTypeId, null, hospitalization.id, actor().staffId, input.content, at,
                ClinicalDocumentStatus.承認済, input.format, actor().takeIf { it.isDoctor }?.staffId,
            ),
        )
        OutpatientRecords.revise(saved)
        enqueue(Topic.入院の内容変更, hospitalization.id)
        return saved
    }

    fun check(hospitalization: Hospitalization, input: InpatientRecordInput, default: OffsetDateTime = AppClock.now()): OffsetDateTime {
        ClinicalDocumentTypeTable.get(input.clinicalDocumentTypeId)
        val at = input.performedAt ?: default
        validate {
            check(input.content.isNotBlank()) { "本文を入力してください" }
            check(!at.isAfter(AppClock.now())) { "まだ来ていない日時の記録は書けません" }
            check(Hospitalizations.isStayingOn(hospitalization, at.toJstDate())) { "実施日時が、入院の期間の外です" }
        }
        DocumentImages.check(input.content, hospitalization.patientId)
        return at
    }
}

class InpatientRecordQuery : Query {
    @GraphQLDescription("UC-028：入院記録を時系列で見る。分類で絞り込める（A1）。削除した記録は、求めたときだけ含める（A2）")
    fun inpatientRecords(hospitalizationId: Long, clinicalDocumentTypeIds: List<Long>? = null, includesDeleted: Boolean = false): List<InpatientRecordView> {
        HospitalizationTable.get(hospitalizationId)
        return InpatientRecords.view(
            InpatientRecords.of(hospitalizationId)
                .filter { includesDeleted || it.status != ClinicalDocumentStatus.削除済 }
                .filter { clinicalDocumentTypeIds == null || it.clinicalDocumentTypeId in clinicalDocumentTypeIds },
        )
    }
}

class InpatientRecordMutation : Mutation {
    @GraphQLDescription("UC-028：入院記録を 1 件追加する")
    fun addInpatientRecord(hospitalizationId: Long, input: InpatientRecordInput): InpatientRecordView =
        view(InpatientRecords.add(HospitalizationTable.lock(hospitalizationId), input))

    @GraphQLDescription("UC-028 A3：入院記録を直す。変更前の内容も残る")
    fun updateInpatientRecord(id: Long, input: InpatientRecordInput): InpatientRecordView {
        val (old, hospitalization) = editable(id)
        val at = InpatientRecords.check(hospitalization, input, old.performedAt)
        val saved = ClinicalDocumentTable.save(
            old.copy(clinicalDocumentTypeId = input.clinicalDocumentTypeId, content = input.content, performedAt = at, format = input.format),
        )
        OutpatientRecords.revise(saved)
        enqueue(Topic.入院の内容変更, hospitalization.id)
        enqueue(Topic.入院の記録の変更, hospitalization.id)
        return view(saved)
    }

    @GraphQLDescription("UC-028 A2：入院記録を削除する。履歴では引き続き見られる")
    fun deleteInpatientRecord(id: Long): InpatientRecordView {
        val (old, hospitalization) = editable(id)
        val saved = ClinicalDocumentTable.save(old.copy(status = ClinicalDocumentStatus.削除済))
        OutpatientRecords.revise(saved)
        enqueue(Topic.入院の内容変更, hospitalization.id)
        enqueue(Topic.入院の記録の変更, hospitalization.id)
        return view(saved)
    }

    @GraphQLDescription("UC-028 A4：独自の分類を足す")
    fun addClinicalDocumentType(name: String, sortOrder: Int): ClinicalDocumentType =
        ClinicalDocumentTypeTable.add(ClinicalDocumentType(0, institutionId(), checkedName(name, 0), false, sortOrder))

    @GraphQLDescription("UC-028：分類の名称と順序を変える。固定の分類は、順序だけを変えられる（BR-061）")
    fun updateClinicalDocumentType(id: Long, name: String, sortOrder: Int): ClinicalDocumentType {
        val old = ClinicalDocumentTypeTable.lock(id)
        if (old.isFixed && name != old.name) reject("固定の分類は改名できません", "BR-061")
        return ClinicalDocumentTypeTable.save(old.copy(name = checkedName(name, id), sortOrder = sortOrder))
    }

    @GraphQLDescription("UC-028：独自の分類を削除する。記録があれば削除できない（BR-061）")
    fun deleteClinicalDocumentType(id: Long): Boolean {
        val type = ClinicalDocumentTypeTable.lock(id)
        validate {
            check(!type.isFixed, "BR-061") { "固定の分類は削除できません" }
            check(!ClinicalDocumentTable.exists { ClinicalDocumentTable.clinicalDocumentTypeId eq id }, "BR-061") { "記録がある分類は削除できません" }
        }
        ClinicalDocumentTypeTable.remove(id)
        return true
    }

    private fun checkedName(name: String, id: Long): String {
        validate {
            check(name.isNotBlank()) { "分類の名称を入力してください" }
            check(ClinicalDocumentTypeTable.list { ClinicalDocumentTypeTable.name eq name.trim() }.none { it.id != id }) { "同じ名称の分類があります" }
        }
        return name.trim()
    }

    private fun editable(id: Long): Pair<ClinicalDocument, Hospitalization> {
        val old = ClinicalDocumentTable.lock(id)
        val hospitalizationId = old.hospitalizationId ?: reject("入院記録ではありません")
        if (old.status == ClinicalDocumentStatus.削除済) reject("削除した記録は変えられません")
        return old to HospitalizationTable.get(hospitalizationId)
    }

    private fun view(record: ClinicalDocument) = InpatientRecords.view(listOf(record)).single()
}
