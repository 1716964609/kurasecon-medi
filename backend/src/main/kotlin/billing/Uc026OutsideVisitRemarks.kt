package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.karte.HospitalizationTable
import com.sunlightjetrans.kurasecon.medi.karte.OutsideVisitRules
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.eq

/** UC-026：受診の内容から、月ごとの摘要を作り直す（BR-056） */
val writeOutsideVisitRemarks = JobHandler { id ->
    val hospitalization = HospitalizationTable.find(id) ?: return@JobHandler
    ReceiptRemarksColumnTable.list { ReceiptRemarksColumnTable.hospitalizationId eq id }.forEach { ReceiptRemarksColumnTable.remove(it.id) }
    OutsideVisitRules.of(id).groupBy { listOf(YearMonth.from(it.visitedOn).toString(), it.institutionCode, it.departmentName, it.reason) }.forEach { (key, visits) ->
        val visit = visits.first()
        val text = "他医療機関受診　理由：${visit.reason}　診療科：${visit.departmentName}　受診日数：${visits.map { it.visitedOn }.distinct().size}日　医療機関コード：${visit.institutionCode}"
        ReceiptRemarksColumnTable.add(ReceiptRemarksColumn(0, hospitalization.patientId, null, null, text, ReceiptRemarksColumnScope.入院, key[0]!!, key[0], id))
    }
}

class ReceiptRemarkQuery : Query {
    @GraphQLDescription("UC-026、UC-068：患者のレセプトの摘要")
    fun receiptRemarks(patientId: Long): List<ReceiptRemarksColumn> {
        PatientTable.get(patientId)
        return ReceiptRemarksColumnTable.list { ReceiptRemarksColumnTable.patientId eq patientId }
    }
}
