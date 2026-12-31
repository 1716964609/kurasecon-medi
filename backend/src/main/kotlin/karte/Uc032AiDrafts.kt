package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.FileTypes
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.atJst
import com.sunlightjetrans.kurasecon.medi.common.get
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less

data class HeardVitalInput(val name: String, val value: String)

data class ConfirmDraftInput(
    @GraphQLDescription("外来診療録に入れるときの受付") val sessionId: Long? = null,
    @GraphQLDescription("入院の記録にするときの入院") val hospitalizationId: Long? = null,
    @GraphQLDescription("入院の記録の実施日時。省けば今。退院した後のサマリーは、退院日の終わり") val performedAt: OffsetDateTime? = null,
)

data class HeardVitalView(
    val name: String,
    val value: String,
    @GraphQLDescription("記録する項目。空なら、記録できる項目がない") val measurementItemId: Long?,
)

data class AiDraftView(
    val draft: AiDraft,
    val vitals: List<HeardVitalView>,
    val confirmedBy: String?,
    @GraphQLDescription("利用者に示す注意（C-005）") val notice: String = AiDrafts.NOTICE,
)

object AiDrafts {
    const val NOTICE = "AI が作った下書きです。内容を確かめて直してから保存してください。診断や治療の判断には使えません。"
    val FROM_SPEECH = setOf(AiDraftKind.診察SOAP, AiDraftKind.看護記録, AiDraftKind.リハビリ記録, AiDraftKind.IC)
    val SUMMARIES = AiDraftKind.entries.toSet() - FROM_SPEECH
    private val FOR_OUTPATIENT = setOf(AiDraftKind.診察SOAP, AiDraftKind.IC)

    /** 記録ごとの、下書きを確認した人の名前。外来診療録に何度も足したときは、最後の人 */
    fun confirmersOf(documentIds: List<Long>): Map<Long, String> {
        val drafts = AiDraftTable.list { AiDraftTable.clinicalDocumentId inList documentIds }.associate { it.clinicalDocumentId!! to it.confirmedBy!! }
        val staff = StaffTable.listByIds(drafts.values)
        return drafts.mapValues { staff.getValue(it.value).name }
    }

    private fun vitalsOf(draft: AiDraft): List<HeardVital> =
        draft.vitals.orEmpty().lines().filter { it.isNotBlank() }.map { HeardVital(it.substringBefore('='), it.substringAfter('=')) }

    fun encode(vitals: List<HeardVital>): String? = vitals.joinToString("\n") { "${it.name}=${it.value}" }.ifEmpty { null }

    private fun vitalCategory() = MeasurementCategoryTable.list { (MeasurementCategoryTable.name eq Measurements.VITALS) and (MeasurementCategoryTable.isStandard eq true) }.single()

    private fun vitalItems(): Map<String, Long> {
        val today = AppClock.today()
        return MeasurementItemTable.list { MeasurementItemTable.measurementCategoryId eq vitalCategory().id }
            .filterNot { with(MeasurementForm) { it.isAbolishedOn(today) } }.associate { it.name to it.id }
    }

    fun view(drafts: List<AiDraft>): List<AiDraftView> {
        val items = if (drafts.any { it.vitals != null }) vitalItems() else emptyMap()
        val staff = StaffTable.listByIds(drafts.mapNotNull { it.confirmedBy })
        return drafts.map { draft -> AiDraftView(draft, vitalsOf(draft).map { HeardVitalView(it.name, it.value, items[it.name]) }, draft.confirmedBy?.let { staff.getValue(it).name }) }
    }

    fun openDraft(id: Long): AiDraft = AiDraftTable.lock(id).also {
        if (it.status != AiDraftStatus.下書き) reject("この下書きは、${if (it.status == AiDraftStatus.確認済) "保存済み" else "破棄済み"}です")
    }

    /** BR-073、BR-076：操作した職員を確認者として残し、正式な記録にする */
    fun confirm(id: Long, input: ConfirmDraftInput): AiDraft {
        val draft = openDraft(id)
        val (document, at) = when {
            (input.sessionId == null) == (input.hospitalizationId == null) -> reject("受付か入院の、どちらか一つを選んでください")
            input.sessionId != null -> outpatient(draft, input.sessionId)
            else -> inpatient(draft, input.hospitalizationId!!, input.performedAt)
        }
        val items = vitalItems()
        val vitals = vitalsOf(draft).map { MeasurementValueInput(items[it.name] ?: reject("「${it.name}」は、バイタルサインの項目にありません"), it.value) }
        if (vitals.isNotEmpty()) Measurements.save(vitalCategory().id, listOf(WardMeasurementRow(draft.patientId, at, vitals)))
        return AiDraftTable.save(draft.copy(clinicalDocumentId = document.id, status = AiDraftStatus.確認済, confirmedBy = actor().staffId, confirmedAt = AppClock.now()))
    }

    private fun outpatient(draft: AiDraft, sessionId: Long): Pair<ClinicalDocument, OffsetDateTime> {
        if (draft.kind !in FOR_OUTPATIENT) reject("${draft.kind}は、外来診療録には入れられません")
        val session = OutpatientRecords.editable(sessionId)
        if (session.patientId != draft.patientId) reject("ほかの患者の下書きです")
        val format = ClinicalDocumentFormat.SOAP.takeIf { draft.kind == AiDraftKind.診察SOAP }
        return OutpatientRecords.append(session, draft.draft, format) to AppClock.now()
    }

    private fun inpatient(draft: AiDraft, hospitalizationId: Long, performedAt: OffsetDateTime?): Pair<ClinicalDocument, OffsetDateTime> {
        val hospitalization = HospitalizationTable.get(hospitalizationId)
        if (hospitalization.patientId != draft.patientId) reject("ほかの患者の下書きです")
        val typeName = when (draft.kind) {
            AiDraftKind.看護記録, AiDraftKind.看護サマリー -> "看護"
            AiDraftKind.リハビリ記録, AiDraftKind.リハビリサマリー -> "リハビリ"
            else -> "入院"
        }
        val type = ClinicalDocumentTypeTable.list { ClinicalDocumentTypeTable.name eq typeName }.first()
        val endOfStay = hospitalization.dischargedOn?.takeIf { hospitalization.status == HospitalizationStatus.退院済 }?.plusDays(1)?.atJst()?.minusMinutes(1)
        val at = performedAt ?: AppClock.now().let { now -> if (draft.kind in SUMMARIES && endOfStay?.isBefore(now) == true) endOfStay else now }
        val format = ClinicalDocumentFormat.SOAP.takeIf { draft.kind in FROM_SPEECH && draft.kind != AiDraftKind.IC }
        return InpatientRecords.add(hospitalization, InpatientRecordInput(type.id, draft.draft, at, format)) to at
    }
}

class AiDraftQuery : Query {
    @GraphQLDescription("UC-032、UC-033：患者の下書き。新しい順に最大 50 件")
    fun aiDrafts(patientId: Long, status: AiDraftStatus = AiDraftStatus.下書き): List<AiDraftView> {
        PatientTable.get(patientId)
        return AiDrafts.view(AiDraftTable.newest(AiDraftTable.id, 50) { (AiDraftTable.patientId eq patientId) and (AiDraftTable.status eq status) })
    }
}

class AiDraftMutation(private val assistant: AiAssistant, private val storage: FileStorage) : Mutation {
    @GraphQLDescription("UC-032：POST /files で送った録音から、記録の下書きを作る。途切れたときは、届いた区切りだけを渡す（A1）")
    fun draftFromRecording(patientId: Long, kind: AiDraftKind, recordingKeys: List<String>): AiDraftView {
        requireSafeAssistant()
        PatientTable.get(patientId)
        if (kind !in AiDrafts.FROM_SPEECH) reject("サマリーは、音声からは作れません")
        if (recordingKeys.isEmpty()) reject("録音がありません")
        val files = recordingKeys.map(storage::get)
        if (files.any { !FileTypes.isRecording(it.mimeType) }) reject("録音ではないファイルが入っています")
        val transcript = assistant.transcribe(files.map { file -> storage.open(file).use { it.readAllBytes() } })
        if (transcript.isBlank()) reject("録音から言葉を聞き取れませんでした")
        val speech = assistant.draftFromSpeech(kind, transcript)
        return AiDrafts.view(
            listOf(
                AiDraftTable.add(
                    AiDraft(
                        0, patientId, null, kind, transcript, speech.draft, AiDraftStatus.下書き, vitals = AiDrafts.encode(speech.vitals),
                        recordingKeys = recordingKeys.joinToString("\n"),
                    ),
                ),
            ),
        ).single()
    }

    @GraphQLDescription("UC-033：期間内の記録から、サマリーの下書きを作る")
    fun draftSummary(patientId: Long, kind: AiDraftKind, from: LocalDate, to: LocalDate): AiDraftView {
        requireSafeAssistant()
        PatientTable.get(patientId)
        validate {
            check(kind in AiDrafts.SUMMARIES) { "サマリーの種類を選んでください" }
            check(from <= to) { "終了日が開始日より前です" }
        }
        val records = ClinicalDocumentTable.list {
            (ClinicalDocumentTable.patientId eq patientId) and (ClinicalDocumentTable.status eq ClinicalDocumentStatus.承認済) and
                (ClinicalDocumentTable.performedAt greaterEq from.atJst()) and (ClinicalDocumentTable.performedAt less to.plusDays(1).atJst())
        }.sortedWith(compareBy({ it.performedAt }, { it.id }))
        if (records.isEmpty()) reject("期間内に承認済みの記録がないので、サマリーを作成できません。期間を変えるか、自分で書いてください")
        val draft = assistant.summarize(kind, records.map { it.performedAt.toJstDate() to it.content })
        return AiDrafts.view(listOf(AiDraftTable.add(AiDraft(0, patientId, null, kind, null, draft, AiDraftStatus.下書き)))).single()
    }

    @GraphQLDescription("UC-032、UC-033：下書きと、聞き取ったバイタルサインを直す")
    fun updateAiDraft(id: Long, draft: String, vitals: List<HeardVitalInput> = emptyList()): AiDraftView {
        val old = AiDrafts.openDraft(id)
        validate {
            check(draft.isNotBlank()) { "本文を入力してください" }
            check(vitals.none { it.name.isBlank() || it.value.isBlank() || '\n' in it.name + it.value || '=' in it.name }) { "バイタルサインの名前と値を入力してください" }
        }
        return AiDrafts.view(listOf(AiDraftTable.save(old.copy(draft = draft, vitals = AiDrafts.encode(vitals.map { HeardVital(it.name, it.value) }))))).single()
    }

    @GraphQLDescription("UC-032、UC-033：確認した下書きを、正式な記録として保存する。操作した職員が確認者になる（BR-073、BR-076）")
    fun confirmAiDraft(id: Long, input: ConfirmDraftInput): AiDraftView = AiDrafts.view(listOf(AiDrafts.confirm(id, input))).single()

    @GraphQLDescription("UC-032 A2：使えない下書きを破棄する。診療録には入らない")
    fun discardAiDraft(id: Long): AiDraftView =
        AiDrafts.view(listOf(AiDraftTable.save(AiDrafts.openDraft(id).copy(status = AiDraftStatus.破棄済)))).single()

    private fun requireSafeAssistant() {
        if (assistant.learnsFromInput) reject("データを学習に使う設定の AI は使えません", "BR-074")
    }
}
