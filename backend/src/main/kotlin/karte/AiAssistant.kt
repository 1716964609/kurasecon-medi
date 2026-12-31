package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.common.institutionId
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** 聞き取ったバイタルサイン。名前は、標準分類「バイタルサイン」の項目名と同じにする */
data class HeardVital(val name: String, val value: String)

/** 録音が空のとき、聞き取れないとき、AI が応答しないときに、同じ文で知らせる */
const val NOT_HEARD = "録音から言葉を聞き取れませんでした"

/** 写真の文字を、どこまで読めたか（UC-100） */
enum class ForeignMedicineReadingResult { 読めた, 一部だけ読めた, 読めない }

data class PhotoText(val result: ForeignMedicineReadingResult, val lines: List<String>)

data class SpeechDraft(val draft: String, val vitals: List<HeardVital>)

/**
 * 記録を書く手伝いをする AI。入力と文書作成の補助だけに使い、診断、治療方針、投薬、緊急度の判断を求めない（BR-075、C-005）。
 * 患者の氏名や番号は渡さない。
 */
interface AiAssistant {
    /** 渡したデータを学習に使うか。使うものは採用しない（BR-074、NFR-017） */
    val learnsFromInput: Boolean

    /** 録音の区切りを、録音した順に渡す */
    fun transcribe(recordings: List<ByteArray>): String
    fun draftFromSpeech(kind: AiDraftKind, transcript: String): SpeechDraft
    fun summarize(kind: AiDraftKind, records: List<Pair<LocalDate, String>>): String

    /** 薬の箱などの写真から、印刷された文字だけを読む。読めないところは返さず、薬の名前を推測しない（BR-460） */
    fun readPhoto(photo: ByteArray, mimeType: String): PhotoText
}

/**
 * アプリの中の代わりの実装（C-003）。外部には何も送らず、何も覚えない。
 * 録音の代わりに UTF-8 の文章を受け取ると、それを話した内容とする。話していないことは書き足さない。
 */
class SimulatedAiAssistant : AiAssistant {
    override var learnsFromInput = false

    /** 写真をどこまで読めるか。医療機関ごとに持つ */
    private val readings = ConcurrentHashMap<Long, ForeignMedicineReadingResult>()

    fun setReading(result: ForeignMedicineReadingResult) { readings[institutionId()] = result }
    fun reading(): ForeignMedicineReadingResult = readings[institutionId()] ?: ForeignMedicineReadingResult.読めた

    fun reset() {
        learnsFromInput = false
        readings.clear()
    }

    override fun transcribe(recordings: List<ByteArray>): String = recordings.joinToString("\n") { spoken(it) ?: PLACEHOLDER }.trim()

    private fun spoken(recording: ByteArray): String? =
        runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(recording)).toString() }.getOrNull()
            ?.takeIf { text -> text.none { it.isISOControl() && it !in "\r\n\t" } }

    override fun draftFromSpeech(kind: AiDraftKind, transcript: String): SpeechDraft {
        val sentences = transcript.split(Regex("(?<=。)|\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        val vitals = VITALS.flatMap { (pattern, names) -> pattern.find(transcript)?.let { found -> names.zip(found.groupValues.drop(1)).map { HeardVital(it.first, it.second) } }.orEmpty() }
        if (kind == AiDraftKind.IC) return SpeechDraft("説明した内容：\n" + sentences.joinToString("\n"), vitals)
        val sections = sentences.groupBy { sentence ->
            when {
                VITALS.any { it.first.containsMatchIn(sentence) } || OBJECTIVE.any { it in sentence } -> "O"
                ASSESSMENT.any { it in sentence } -> "A"
                PLAN.any { it in sentence } -> "P"
                else -> "S"
            }
        }
        return SpeechDraft(listOf("S", "O", "A", "P").joinToString("\n") { "$it: ${sections[it]?.joinToString("") ?: NOT_SPOKEN}" }, vitals)
    }

    override fun summarize(kind: AiDraftKind, records: List<Pair<LocalDate, String>>): String =
        "$kind\n経過：\n" + records.joinToString("\n") { (date, content) -> "$date　${content.lines().joinToString(" ") { it.trim() }.trim()}" }

    /** どの写真でも、決まった架空の薬の箱の文字を返す */
    override fun readPhoto(photo: ByteArray, mimeType: String): PhotoText = reading().let { result ->
        when (result) {
            ForeignMedicineReadingResult.読めた -> PhotoText(result, FICTIONAL_BOX)
            ForeignMedicineReadingResult.一部だけ読めた -> PhotoText(result, FICTIONAL_BOX.take(1))
            ForeignMedicineReadingResult.読めない -> PhotoText(result, emptyList())
        }
    }

    private companion object {
        val FICTIONAL_BOX = listOf("架空止痛片", "通用名称：架空酚片", "成分：架空酚 0.3g", "剂型：片剂", "国药准字H00000000", "架空制药有限公司")
        const val PLACEHOLDER = "（代わりの実装では、音声を文字にできません）"
        const val NOT_SPOKEN = "（発言なし）"
        val OBJECTIVE = listOf("所見", "聴診", "検査結果")
        val ASSESSMENT = listOf("と考え", "評価は", "診断")
        val PLAN = listOf("予定", "しましょう", "続けます", "処方", "計画は")
        val VITALS = listOf(
            Regex("体温[はが]?\\s*([0-9]{2}(?:\\.[0-9])?)") to listOf("体温"),
            Regex("血圧[はが]?\\s*([0-9]{2,3})\\s*(?:の|/|／)\\s*([0-9]{2,3})") to listOf("収縮期血圧", "拡張期血圧"),
            Regex("脈拍?[はが]?\\s*([0-9]{2,3})") to listOf("脈拍"),
            Regex("呼吸数?[はが]?\\s*([0-9]{1,2})") to listOf("呼吸"),
            Regex("(?:SpO2|サチュレーション|酸素飽和度)[はが]?\\s*([0-9]{2,3})") to listOf("SpO2"),
        )
    }
}
