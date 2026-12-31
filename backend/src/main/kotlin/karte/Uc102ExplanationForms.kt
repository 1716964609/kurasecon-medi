package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requireDoctor
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.deleteWhere

enum class ExplanationFormState { 承認待ち, 開始前, 使用中, 終了 }

data class ExplanationFormTextInput(
    val language: String,
    val content: String,
    val origin: ExplanationFormTextOrigin,
    val backTranslation: String? = null,
)

data class ExplanationFormInput(
    val name: String,
    val isImportant: Boolean,
    @GraphQLDescription("3 問まで") val questions: List<String>,
    val validFrom: LocalDate,
    @GraphQLDescription("日本語を必ず一つ含める（BR-476）") val texts: List<ExplanationFormTextInput>,
)

data class ExplanationFormView(
    val form: ExplanationForm,
    @GraphQLDescription("日本語を先に返す") val texts: List<ExplanationFormText>,
    val state: ExplanationFormState,
    @GraphQLDescription("この版を使った記録の数") val usedCount: Int,
    @GraphQLDescription("承認の前に直すこと。段落の数が合わない言語など（手順 4）") val problems: List<String>,
)

object ExplanationForms {
    const val JAPANESE = "日本語"
    private const val MAX_QUESTIONS = 3
    private val PARAGRAPH_BREAK = Regex("\\r?\\n[ \\t\u3000]*(?:\\r?\\n[ \\t\u3000]*)+")

    fun questionsOf(form: ExplanationForm): List<String> = form.questions?.lines().orEmpty()

    private fun paragraphsOf(content: String) = content.trim().split(PARAGRAPH_BREAK).size

    fun textsOf(formIds: Collection<Long>): Map<Long, List<ExplanationFormText>> =
        if (formIds.isEmpty()) emptyMap() else ExplanationFormTextTable.list { ExplanationFormTextTable.explanationFormId inList formIds }
            .sortedBy { it.language != JAPANESE }.groupBy { it.explanationFormId }

    fun stateOf(form: ExplanationForm, today: LocalDate = AppClock.today()): ExplanationFormState = when {
        form.approvedBy == null -> ExplanationFormState.承認待ち
        today < form.validFrom -> ExplanationFormState.開始前
        form.validTo != null && today > form.validTo -> ExplanationFormState.終了
        else -> ExplanationFormState.使用中
    }

    private fun problemsOf(form: ExplanationForm, texts: List<ExplanationFormText>): List<String> {
        if (form.approvedBy != null) return emptyList()
        val expected = texts.first { it.language == JAPANESE }.let { paragraphsOf(it.content) }
        return texts.filter { it.language != JAPANESE }.flatMap { text ->
            listOfNotNull(
                paragraphsOf(text.content).takeIf { it != expected }?.let { "${text.language}の段落の数（$it）が、日本語（$expected）と合いません" },
                "${text.language}は機械翻訳なので、大事な説明には使えません".takeIf { form.isImportant && text.origin == ExplanationFormTextOrigin.機械翻訳 },
            )
        }
    }

    fun view(forms: List<ExplanationForm>): List<ExplanationFormView> {
        val texts = textsOf(forms.map { it.id })
        val used = Explanations.usedCounts(forms.map { it.id })
        return forms.map { form -> texts.getValue(form.id).let { ExplanationFormView(form, it, stateOf(form), used[form.id] ?: 0, problemsOf(form, it)) } }
    }

    private fun versionsOf(name: String): List<ExplanationForm> = ExplanationFormTable.list { ExplanationFormTable.name eq name }.sortedBy { it.version }

    /** 承認待ちの版は書き直し、承認した版からは次の版を作る。前の版は、新しい版を承認するまで使い続ける */
    fun save(id: Long?, input: ExplanationFormInput): ExplanationForm {
        serialize(LOCK)
        val source = id?.let(ExplanationFormTable::lock)
        val name = input.name.trim()
        val siblings = versionsOf(source?.name ?: name)
        val pending = source?.takeIf { it.approvedBy == null }
        val approved = siblings.filter { it.approvedBy != null }
        val questions = input.questions.map { it.trim() }.filter { it.isNotEmpty() }
        validate {
            check(name.isNotEmpty()) { "説明文書の名前を入力してください" }
            when {
                source == null -> check(siblings.isEmpty()) { "同じ名前の説明文書があります。文を直すときは、その文書から新しい版を作ってください" }
                name != source.name && approved.isNotEmpty() -> add("承認した版がある説明文書の名前は変えられません。別の文書として登録してください")
                name != source.name -> check(versionsOf(name).isEmpty()) { "同じ名前の説明文書があります" }
            }
            if (source != null && pending == null) check(siblings.none { it.approvedBy == null }) { "承認を待っている版があります。その版を直してください" }
            approved.maxOfOrNull { it.validFrom }?.let { last -> if (source != null) check(input.validFrom > last) { "開始日を、前の版の開始日（$last）より後にしてください" } }
            check(questions.size <= MAX_QUESTIONS) { "理解を確かめる質問は、$MAX_QUESTIONS 問までです" }
            check(questions.none { '\n' in it }) { "質問は、1 問を 1 行で入力してください" }
            checkTexts(input.texts) { isValid, rule, reason -> check(isValid, rule) { reason } }
        }
        val record = ExplanationForm(
            pending?.id ?: 0, institutionId(), name, pending?.version ?: ((siblings.lastOrNull()?.version ?: 0) + 1), input.isImportant, questions.joinToString("\n").ifEmpty { null }, actor().staffId, null, input.validFrom,
        )
        val saved = if (pending == null) ExplanationFormTable.add(record) else ExplanationFormTable.save(record)
        if (pending != null) ExplanationFormTextTable.deleteWhere { explanationFormId eq saved.id }
        ExplanationFormTextTable.addAll(
            input.texts.map { ExplanationFormText(0, saved.id, it.language.trim(), it.content.trim(), it.origin, it.backTranslation?.trim()?.ifEmpty { null }, ExplanationFormTextStatus.下書き) },
        )
        return saved
    }

    private fun checkTexts(texts: List<ExplanationFormTextInput>, check: (Boolean, String?, String) -> Unit) {
        val languages = texts.map { it.language.trim() }
        check(languages.count { it == JAPANESE } == 1, "BR-476", "日本語の文を、一つだけ入れてください")
        check(languages.none { it.isEmpty() }, null, "言語を選んでください")
        languages.groupingBy { it }.eachCount().filter { it.value > 1 && it.key != JAPANESE && it.key.isNotEmpty() }.keys.forEach { check(false, "BR-476", "${it}の文が二つ以上あります。一つの言語に、文は一つです") }
        for ((text, language) in texts.zip(languages).filter { it.second.isNotEmpty() }) {
            check(text.content.isNotBlank(), null, "${language}の文を入力してください")
            if (text.origin == ExplanationFormTextOrigin.機械翻訳) {
                check(language != JAPANESE, "BR-477", "日本語の文の出どころに、機械翻訳は選べません")
                check(!text.backTranslation.isNullOrBlank(), "BR-477", "${language}は機械翻訳なので、逆翻訳した日本語を入力してください")
            }
            check(text.origin != ExplanationFormTextOrigin.自院の日本語 || language == JAPANESE, "BR-477", "${language}の出どころに、「自院の日本語」は選べません")
        }
    }

    /** 承認すると使えるようになり、前の版は、その前日で終わる。開始日を過ぎてから承認したときは、今日から使う */
    fun approve(id: Long): ExplanationForm {
        requireDoctor("説明文書の承認", "BR-478")
        serialize(LOCK)
        val form = ExplanationFormTable.lock(id)
        if (form.approvedBy != null) reject("この版は、すでに承認されています")
        if (form.registeredBy == actor().staffId) reject("登録した人と同じ人は承認できません。ほかの医師に頼んでください", "BR-478", ErrorCode.FORBIDDEN)
        val problems = view(listOf(form)).single().problems
        validate { problems.forEach { add(it) } }
        val validFrom = maxOf(form.validFrom, AppClock.today())
        versionsOf(form.name).lastOrNull { it.approvedBy != null }?.let { ExplanationFormTable.save(it.copy(validTo = validFrom.minusDays(1))) }
        ExplanationFormTextTable.saveAll(textsOf(listOf(id)).getValue(id).map { it.copy(status = ExplanationFormTextStatus.承認済) })
        return ExplanationFormTable.save(form.copy(approvedBy = actor().staffId, validFrom = validFrom))
    }

    private fun ExplanationFormTextTable.saveAll(texts: List<ExplanationFormText>) = texts.forEach(::overwrite)

    fun delete(id: Long) {
        val form = ExplanationFormTable.lock(id)
        if (form.approvedBy != null) reject("承認した版は消せません。使った記録と一緒に残します")
        ExplanationFormTextTable.deleteWhere { explanationFormId eq id }
        ExplanationFormTable.remove(id)
    }

    private const val LOCK = "explanation_form"
}

class ExplanationFormQuery : Query {
    @GraphQLDescription("UC-102：説明文書のすべての版。名前の順、同じ名前では新しい版から")
    fun explanationForms(): List<ExplanationFormView> = ExplanationForms.view(ExplanationFormTable.listAll().sortedWith(compareBy<ExplanationForm> { it.name }.thenByDescending { it.version }))
}

class ExplanationFormMutation : Mutation {
    @GraphQLDescription("UC-102 手順 2～5、A2：説明文書を登録する。id を省けば新しい文書、承認待ちの版を渡せばその版を直し、承認した版を渡せば次の版を作る")
    fun saveExplanationForm(input: ExplanationFormInput, id: Long? = null): ExplanationFormView {
        requirePermission(MASTER_EDIT)
        return view(ExplanationForms.save(id, input))
    }

    @GraphQLDescription("UC-102 手順 6、BR-478：医師が承認する。登録した人は承認できない")
    fun approveExplanationForm(id: Long): ExplanationFormView = view(ExplanationForms.approve(id))

    @GraphQLDescription("UC-102：承認待ちの版を消す")
    fun deleteExplanationForm(id: Long): Boolean {
        requirePermission(MASTER_EDIT)
        ExplanationForms.delete(id)
        return true
    }

    private fun view(form: ExplanationForm) = ExplanationForms.view(listOf(form)).single()
}
