package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.common.SimplePdf
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requireDoctor
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.statements.StatementType
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager

data class ExplanationStartInput(
    val patientId: Long,
    val sessionId: Long? = null,
    val hospitalizationId: Long? = null,
    val explanationFormId: Long,
    val language: String,
    val listener: String,
    val interpretation: ExplanationRecordInterpretation,
    val interpreterName: String? = null,
    val interpretationReason: String? = null,
    val isLateEntry: Boolean,
)

data class ExplanationAnswerInput(
    val addedText: String? = null,
    val patientWords: String? = null,
    val understanding: ExplanationRecordUnderstanding? = null,
    val decision: ExplanationRecordDecision? = null,
    val decisionReason: String? = null,
    val signatureFileId: Long? = null,
)

data class ExplanationRecordView(
    val record: ExplanationRecord,
    val formName: String,
    val formVersion: Int,
    val isImportant: Boolean,
    @GraphQLDescription("理解を確かめる質問") val questions: List<String>,
    @GraphQLDescription("まだ空の項目（BR-467）") val missing: List<String>,
)

private fun String?.clean() = this?.trim()?.ifEmpty { null }

/** 医療通訳でない人か機械が訳したので、大事な説明では理由が要る（UC-101 A2・A3） */
private val NEEDS_REASON = setOf(ExplanationRecordInterpretation.家族や知人, ExplanationRecordInterpretation.翻訳機器)

object Explanations {
    fun usedCounts(formIds: Collection<Long>): Map<Long, Int> {
        if (formIds.isEmpty()) return emptyMap()
        val count = ExplanationRecordTable.id.count()
        return ExplanationRecordTable.select(ExplanationRecordTable.explanationFormId, count).where { ExplanationRecordTable.explanationFormId inList formIds }
            .groupBy(ExplanationRecordTable.explanationFormId).associate { it[ExplanationRecordTable.explanationFormId] to it[count].toInt() }
    }

    /**
     * 患者ごとに、最後の答えが「同意しない」か「考えたい」の説明文書の名前（A5）。
     * 直した記録の順番は、直した日時ではなく、最初に説明した日時で決める
     */
    fun unagreed(patientIds: Collection<Long>): Map<Long, List<String>> {
        if (patientIds.isEmpty()) return emptyMap()
        val sql = """
            WITH RECURSIVE chain AS (
                SELECT r.id AS last_id, r.previous_record_id, r.started_at FROM explanation_record r WHERE r.status = '確定' AND r.decision IS NOT NULL AND r.patient_id IN (${patientIds.joinToString()})
                UNION ALL SELECT c.last_id, r.previous_record_id, r.started_at FROM chain c JOIN explanation_record r ON r.id = c.previous_record_id
            )
            SELECT patient_id, name FROM (
                SELECT DISTINCT ON (r.patient_id, f.name) r.patient_id, f.name, r.decision FROM chain c
                JOIN explanation_record r ON r.id = c.last_id JOIN explanation_form f ON f.id = r.explanation_form_id
                WHERE c.previous_record_id IS NULL ORDER BY r.patient_id, f.name, c.started_at DESC, r.id DESC
            ) latest WHERE decision <> '同意する' ORDER BY patient_id, name
        """
        return TransactionManager.current().exec(sql, explicitStatementType = StatementType.SELECT) { rows -> buildList { while (rows.next()) add(rows.getLong(1) to rows.getString(2)) } }.orEmpty().groupBy({ it.first }, { it.second })
    }

    fun view(records: List<ExplanationRecord>): List<ExplanationRecordView> {
        val forms = ExplanationFormTable.listByIds(records.map { it.explanationFormId })
        return records.map { record ->
            val form = forms.getValue(record.explanationFormId)
            ExplanationRecordView(record, form.name, form.version, form.isImportant, ExplanationForms.questionsOf(form), missingOf(record, form))
        }
    }

    /** BR-467：残すもののうち、空の項目 */
    private fun missingOf(record: ExplanationRecord, form: ExplanationForm): List<String> = with(record) {
        listOfNotNull(
            "訳した人の氏名".takeIf { interpretation != ExplanationRecordInterpretation.通訳なし && interpreterName == null },
            "医療通訳を使わなかった理由".takeIf { form.isImportant && interpretation in NEEDS_REASON && interpretationReason == null },
            "${language}の文".takeIf { language != ExplanationForms.JAPANESE && shownTranslation == null },
            "書き足した内容".takeIf { addedText == null },
            "患者の言葉".takeIf { patientWords == null },
            "理解の確認".takeIf { understanding == null },
            "同意するかどうか".takeIf { decision == null },
            "理由".takeIf { needsDecisionReason(this) && decisionReason == null },
            "署名".takeIf { signatureFileId == null },
        )
    }

    private fun needsDecisionReason(record: ExplanationRecord) = record.understanding == ExplanationRecordUnderstanding.確かめられなかった ||
        record.decision == ExplanationRecordDecision.同意しない || record.decision == ExplanationRecordDecision.考えたい

    fun start(input: ExplanationStartInput): ExplanationRecord {
        requireDoctor(OPERATION, "BR-467")
        PatientTable.get(input.patientId)
        val form = ExplanationFormTable.get(input.explanationFormId)
        val texts = ExplanationForms.textsOf(listOf(form.id)).getValue(form.id).filter { it.status == ExplanationFormTextStatus.承認済 }.associateBy { it.language }
        val language = input.language.trim()
        val session = input.sessionId?.let(SessionTable::get)
        val stay = input.hospitalizationId?.let(HospitalizationTable::get)
        validate {
            check((session == null) != (stay == null)) { "外来の受診か入院の、どちらか一つを選んでください" }
            check((session?.patientId ?: input.patientId) == input.patientId && (stay?.patientId ?: input.patientId) == input.patientId) { "ほかの患者の受診か入院です" }
            check(stay == null || Hospitalizations.isStayingOn(stay, AppClock.today())) { "いま入院している患者だけに記録できます。入院の前と退院の後は、外来の受診で記録してください" }
            check(ExplanationForms.stateOf(form) == ExplanationFormState.使用中) { "この説明文書の版は、いまは使えません。使用中の版を選んでください" }
            check(input.listener.isNotBlank()) { "説明した相手を入力してください" }
            check(language.isNotEmpty()) { "使う言語を選んでください" }
        }
        return ExplanationRecordTable.add(
            ExplanationRecord(
                0, input.patientId, input.sessionId, input.hospitalizationId, form.id, actor().staffId, input.listener.trim(), language, input.interpretation, input.interpreterName.clean(), input.interpretationReason.clean(),
                texts.getValue(ExplanationForms.JAPANESE).content, texts[language]?.content?.takeIf { language != ExplanationForms.JAPANESE },
                startedAt = AppClock.now(), isLateEntry = input.isLateEntry, status = ExplanationRecordStatus.下書き,
            ),
        )
    }

    /** 自分が説明した下書き */
    private fun ownDraft(id: Long): ExplanationRecord {
        requireDoctor(OPERATION, "BR-467")
        val record = ExplanationRecordTable.lock(id)
        if (record.status != ExplanationRecordStatus.下書き) reject("確定した説明の記録は変えられません。直すときは、新しい版を作ってください", "BR-472")
        requireExplainer(record)
        return record
    }

    private fun requireExplainer(record: ExplanationRecord) {
        if (record.explainedBy != actor().staffId) reject("説明した医師だけが、この記録を書けます", "BR-467", ErrorCode.FORBIDDEN)
    }

    fun save(id: Long, input: ExplanationAnswerInput): ExplanationRecord {
        val draft = ownDraft(id)
        input.signatureFileId?.let { fileId ->
            val file = PatientFileTable.get(fileId)
            if (file.patientId != draft.patientId) reject("署名の画像が、この患者のものではありません")
            if (!file.mimeType.startsWith("image/")) reject("署名には、画像を選んでください")
        }
        return ExplanationRecordTable.save(
            draft.copy(
                addedText = input.addedText.clean(), patientWords = input.patientWords.clean(), understanding = input.understanding, decision = input.decision, decisionReason = input.decisionReason.clean(),
                signatureFileId = input.signatureFileId,
            ),
        )
    }

    fun discard(id: Long) = ExplanationRecordTable.remove(ownDraft(id).id)

    /** 手順 9・10。終えた日時を記録し、PDF と診療録の見出しを残す。直した記録なら、前の記録を「訂正済」にする */
    fun confirm(id: Long, storage: FileStorage): ExplanationRecord {
        val draft = ownDraft(id)
        val form = ExplanationFormTable.get(draft.explanationFormId)
        validate {
            check(draft.understanding != null, "BR-471") { "患者が理解したことを確かめられたかどうかを選んでください" }
            check(draft.understanding != ExplanationRecordUnderstanding.確かめられなかった || draft.decision != ExplanationRecordDecision.同意する, "BR-471") { "理解を確かめられなかったときは、「同意する」を選べません" }
            check(!needsDecisionReason(draft) || draft.decisionReason != null, "BR-467") { "理解を確かめられなかった理由か、患者が同意しない、または考えたい理由を入力してください" }
            if (form.isImportant) {
                check(draft.interpretation !in NEEDS_REASON || draft.interpretationReason != null, "BR-468") { "大事な説明で医療通訳を使わなかった理由がありません。理由を入れて、記録を始め直してください" }
                check(draft.interpretation != ExplanationRecordInterpretation.翻訳機器, "BR-469") { "大事な説明は、翻訳機器だけでは確定できません。医療通訳を頼んで、記録を始め直してください" }
            }
        }
        val previous = draft.previousRecordId?.let(ExplanationRecordTable::lock)
        val confirmed = draft.copy(status = ExplanationRecordStatus.確定, endedAt = AppClock.now())
        val stored = storage.save(institutionId(), "application/pdf", SimplePdf.multilingual("説明の記録", printed(confirmed, form)).inputStream())
        val title = "説明の記録 ${confirmed.startedAt.toJstDate()} ${form.name}".take(TITLE_LENGTH)
        val file = PatientFileTable.add(PatientFile(0, draft.patientId, null, title, null, stored.mimeType, stored.key, AppClock.now()))
        val saved = ExplanationRecordTable.save(confirmed.copy(pdfFileId = file.id))
        if (previous != null) ExplanationRecordTable.save(previous.copy(status = ExplanationRecordStatus.訂正済))
        writeHeadline(saved, form)
        return saved
    }

    /** 最初に説明を始めた日時。退院した後に直しても、入院中の説明として残す */
    private tailrec fun firstStartOf(record: ExplanationRecord): OffsetDateTime =
        if (record.previousRecordId == null) record.startedAt else firstStartOf(ExplanationRecordTable.get(record.previousRecordId))

    private fun writeHeadline(record: ExplanationRecord, form: ExplanationForm) {
        val marks = listOfNotNull("前の記録（番号 ${record.previousRecordId}）を直したもの".takeIf { record.previousRecordId != null }, LATE.takeIf { record.isLateEntry })
        val content = "【説明の記録】${form.name}（第 ${form.version} 版）　言語：${record.language}　訳した人：${record.interpretation.name}　理解：${record.understanding!!.name}　答え：${record.decision?.name ?: NONE}" +
            "　記録の番号：${record.id}${marks.joinToString("") { "　$it" }}"
        if (record.hospitalizationId != null) {
            val type = ClinicalDocumentTypeTable.list { ClinicalDocumentTypeTable.name eq "入院" }.first()
            InpatientRecords.add(HospitalizationTable.lock(record.hospitalizationId), InpatientRecordInput(type.id, content, firstStartOf(record)))
            return
        }
        val sessionId = record.sessionId!!
        serialize("record:$sessionId")
        val session = SessionTable.lock(sessionId)
        val editor = OutpatientLocks.current(sessionId)
        // 別の人が開いたまま保存すると、足した見出しが消えてしまう
        if (editor != null && editor.staffId != actor().staffId) reject("${StaffTable.get(editor.staffId).name}が診療録を編集しています。終わってから確定してください", "BR-057")
        // 2 分を過ぎたロックの持ち主が、古い画面で保存して見出しを消さないように、開き直してもらう
        if (editor == null) OutpatientLocks.release(sessionId)
        OutpatientRecords.append(session, content, null)
    }

    /** A6：直すための下書き。署名は写さない。日時は、いま書いていることが分かるように、サーバーの時計で記録し直す（BR-470） */
    fun correct(id: Long, reason: String): ExplanationRecord {
        requireDoctor(OPERATION, "BR-467")
        val record = ExplanationRecordTable.lock(id)
        requireExplainer(record)
        validate {
            check(record.status == ExplanationRecordStatus.確定, "BR-472") { if (record.status == ExplanationRecordStatus.下書き) "下書きは、そのまま直せます" else "この記録は、すでに直されています。新しいほうの記録を直してください" }
            check(reason.isNotBlank(), "BR-472") { "直す理由を入力してください" }
            check(record.status != ExplanationRecordStatus.確定 || !ExplanationRecordTable.exists { ExplanationRecordTable.previousRecordId eq id }) { "この記録を直している下書きがあります。その下書きを使ってください" }
        }
        return ExplanationRecordTable.add(
            record.copy(
                id = 0, signatureFileId = null, startedAt = AppClock.now(), endedAt = null, isLateEntry = true, status = ExplanationRecordStatus.下書き, previousRecordId = id, correctionReason = reason.trim(), pdfFileId = null,
            ),
        )
    }

    /** 1 枚で、だれが、いつ、どの言葉で、何を伝え、患者がどう答えたかを示す（BR-467） */
    private fun printed(record: ExplanationRecord, form: ExplanationForm): List<String> {
        val patient = PatientTable.get(record.patientId)
        val institution = MedicalInstitutionTable.get(institutionId())
        val doctor = StaffTable.get(record.explainedBy)
        val previous = record.previousRecordId?.let(ExplanationRecordTable::get)
        val signature = record.signatureFileId?.let(PatientFileTable::get)
        return with(record) {
            listOfNotNull(
                institution.name, "患者番号　${patient.patientNumber}", "氏名　${patient.name}", "生年月日　${patient.birthDate ?: ""}", "",
                "説明文書　${form.name}（第 ${form.version} 版）${if (form.isImportant) "　大事な説明" else ""}",
                "始めた日時　${format(startedAt)}", "終えた日時　${endedAt?.let(::format)}", LATE.takeIf { isLateEntry },
                "説明した医師　${doctor.name}", "説明した相手　$listener", "言語　$language", "訳した人　${interpretation.name}${interpreterName?.let { "　$it" }.orEmpty()}",
                interpretationReason?.let { "医療通訳を使わなかった理由　$it" },
                previous?.let { "直す前の記録　番号 ${it.id}（${format(it.startedAt)}）" }, correctionReason?.let { "直した理由　$it" },
            ) + listOf("", "見せた文（日本語）", shownJapanese) + (shownTranslation?.let { listOf("", "見せた文（$language）", it) }.orEmpty()) +
                section("書き足した内容", addedText) + section("患者の言葉", patientWords) +
                listOf("", "理解の確認　${understanding!!.name}", "患者の答え　${decision?.name ?: NONE}") + listOfNotNull(decisionReason?.let { "理由　$it" }) +
                listOf(
                    if (signature == null) "署名　$NONE" else "署名　あり（患者のファイルの番号 ${signature.id}）",
                    "　画面に書いた署名の画像です。電子署名の法律にもとづく署名ではありません。".takeIf { signature != null }.orEmpty(),
                    "空の項目　${missingOf(this, form).joinToString("、").ifEmpty { NONE }}",
                )
        }
    }

    private fun section(title: String, content: String?) = listOf("", title, content ?: NONE)
    private fun format(at: OffsetDateTime) = at.atZoneSameInstant(JST).format(MINUTES)

    private const val OPERATION = "説明の記録"
    private const val LATE = "後から記録"
    private const val NONE = "なし"
    private const val TITLE_LENGTH = 200
    private val MINUTES = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
}

class ExplanationQuery : Query {
    @GraphQLDescription("UC-101：患者の説明の記録。下書きと訂正済も含む。新しい順")
    fun explanationRecords(patientId: Long): List<ExplanationRecordView> {
        PatientTable.get(patientId)
        return Explanations.view(ExplanationRecordTable.list { ExplanationRecordTable.patientId eq patientId }.sortedWith(compareByDescending<ExplanationRecord> { it.startedAt }.thenByDescending { it.id }))
    }
}

class ExplanationMutation(private val storage: FileStorage) : Mutation {
    @GraphQLDescription("UC-101 手順 1～4：説明を始める。始めた日時は、サーバーの時計で記録する")
    fun startExplanation(input: ExplanationStartInput): ExplanationRecordView = view(Explanations.start(input))

    @GraphQLDescription("UC-101 手順 5～8：下書きに、患者の答えを書く")
    fun saveExplanation(id: Long, input: ExplanationAnswerInput): ExplanationRecordView = view(Explanations.save(id, input))

    @GraphQLDescription("UC-101 手順 9・10：確定する。PDF を患者のファイルに保存し、診療録に見出しを足す")
    fun confirmExplanation(id: Long): ExplanationRecordView = view(Explanations.confirm(id, storage))

    @GraphQLDescription("UC-101：下書きを捨てる")
    fun discardExplanation(id: Long): Boolean {
        Explanations.discard(id)
        return true
    }

    @GraphQLDescription("UC-101 A6：確定した記録を直すための、新しい下書きを作る。前の記録は、新しいほうを確定したときに「訂正済」にする")
    fun correctExplanation(id: Long, reason: String): ExplanationRecordView = view(Explanations.correct(id, reason))

    private fun view(record: ExplanationRecord) = Explanations.view(listOf(record)).single()
}
