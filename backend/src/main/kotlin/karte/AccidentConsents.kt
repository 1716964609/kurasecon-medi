package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.common.reject
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.inList

/** 診療の情報を保険会社に渡すことへの同意。相手と内容ごとに確かめる（BR-319、BR-340） */
object AccidentConsents {
    fun ofAccidents(accidentIds: Collection<Long>): List<AccidentDisclosureConsent> =
        AccidentDisclosureConsentTable.list { AccidentDisclosureConsentTable.patientTrafficAccidentId inList accidentIds }.sortedWith(compareBy({ it.consentedOn }, { it.id }))

    fun documentsOf(consent: AccidentDisclosureConsent): List<AccidentDocument> = with(consent) {
        listOf(
            AccidentDocument.診断書 to coversCertificate, AccidentDocument.診療報酬明細書 to coversStatement, AccidentDocument.後遺障害診断書 to coversResidualCertificate,
            AccidentDocument.画像 to coversImage, AccidentDocument.照会への回答 to coversInquiry,
        ).filter { it.second }.map { it.first }
    }

    /** その日に、その相手に渡せない文書。取消日からは渡せない（UC-081 A5） */
    fun missing(consents: List<AccidentDisclosureConsent>, accidentInsurerId: Long, documents: Collection<AccidentDocument>, on: LocalDate): List<AccidentDocument> {
        val covered = consents.filter { it.trafficAccidentInsurerId == accidentInsurerId && it.consentedOn <= on && (it.revokedOn == null || on < it.revokedOn) }.flatMap(::documentsOf).toSet()
        return documents.filter { it !in covered }
    }

    /** 保険会社に渡す文書を読み出す直前に確かめる（BR-340、NFR-049） */
    fun require(accidentId: Long, accidentInsurerId: Long, documents: Collection<AccidentDocument>, on: LocalDate) {
        val missing = missing(ofAccidents(listOf(accidentId)), accidentInsurerId, documents, on)
        if (missing.isNotEmpty()) reject("この保険会社に${missing.joinToString("と") { "「$it」" }}を渡すことへの、有効な同意がありません", "BR-340")
    }
}
