package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.nio.charset.Charset
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.jdbc.select

data class PatientInput(
    val patientNumber: String,
    @GraphQLDescription("保険証のとおりに書く") val name: String,
    val kana: String,
    @GraphQLDescription("分からなければ空のままでよい。会計の前に補う（A1）") val birthDate: LocalDate? = null,
    val sex: PatientSex,
    val postalCode: String? = null,
    val address: String? = null,
    val phoneNumber: String? = null,
    val note: String? = null,
    @GraphQLDescription("練習用の患者（A2）") val isTest: Boolean = false,
    val formerName: String? = null,
    val diedAt: OffsetDateTime? = null,
) {
    internal fun toRecord(id: Long) = Patient(
        id, institutionId(), patientNumber, PersonNames.tidy(name), PersonNames.tidy(kana), birthDate, sex, postalCode, address, phoneNumber, note, isTest,
        formerName?.let(PersonNames::tidy)?.ifEmpty { null }, diedAt,
    )
}

data class PatientView(
    val patient: Patient,
    @GraphQLDescription("年齢の表示（BR-027）。生年月日がなければ空") val age: String?,
    @GraphQLDescription("同姓同名の印（BR-024）") val hasSameName: Boolean,
    @GraphQLDescription("請求から除外する患者か（BR-026）") val isExcludedFromClaim: Boolean,
    @GraphQLDescription("請求で使う氏名（BR-025）") val claimName: String,
    @GraphQLDescription("会計ができるか。生年月日がなければできない（A1）") val canBeAccounted: Boolean,
    @GraphQLDescription("氏名の横に出す、アレルギーと感染症の注意（BR-223）") val alerts: PatientAlerts,
)

/** 満年齢。誕生日の前日に 1 歳増える（BR-027） */
object Ages {
    private fun between(birthDate: LocalDate, date: LocalDate) = birthDate.until(date.plusDays(1))

    fun yearsOn(birthDate: LocalDate, date: LocalDate): Int = between(birthDate, date).years

    /** その年齢になる日 */
    fun dateOfTurning(birthDate: LocalDate, age: Int): LocalDate = birthDate.plusYears(age.toLong()).let {
        // 2 月 29 日生まれは、平年では 2 月 28 日の終わりに年を取る
        if (it.dayOfMonth != birthDate.dayOfMonth) it else it.minusDays(1)
    }

    fun display(birthDate: LocalDate, date: LocalDate): String {
        val age = between(birthDate, date)
        return when {
            age.years >= 20 -> "${age.years}歳"
            age.years >= 1 -> "${age.years}歳${age.months}か月"
            else -> "${age.months}か月${maxOf(age.days - 1, 0)}日"
        }
    }
}

/** 患者の氏名の空白を、そろえて保存する（BR-490）。職員の氏名には使わない */
object PersonNames {
    private val SPACES = Regex("[\\s\u00A0\u3000]+")

    /** 漢字と仮名。前からあるデータをそろえた V101 と同じ範囲 */
    private val JAPANESE = Regex("[\u3005\u3007\u3041-\u30FA\u30FC-\u30FF\u31F0-\u31FF\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF\uFF66-\uFF9F\\x{20000}-\\x{3FFFF}]")

    /** 前後の空白を取り、続いた空白は 1 個にする。漢字か仮名が入っていれば全角、なければ半角にする */
    fun tidy(name: String): String = SPACES.split(name).filter { it.isNotEmpty() }.joinToString(if (JAPANESE.containsMatchIn(name)) "\u3000" else " ")
}

/** 空白を除いた氏名と読み。データベースが自動で作る列なので、読むだけにする */
object PatientNames : Table("patient") {
    private val SPACE = Regex("[\\s\u3000]+")
    val id = long("id")
    val birthDate = date("birth_date").nullable()
    val nameKey = text("name_key")
    val kanaKey = text("kana_key")

    fun keyOf(value: String) = value.replace(SPACE, "")

    /** BR-024：漢字氏名または読みが、ほかの患者と同じ患者。生年月日が違っても同姓同名とする。氏名のほかの表記も比べる（UC-099） */
    fun sharedBy(patients: List<Patient>): Set<Long> {
        if (patients.isEmpty()) return emptySet()
        val rows = select(id, nameKey, kanaKey)
            .where { (nameKey inList patients.map { keyOf(it.name) }.toSet()) or (kanaKey inList patients.map { keyOf(it.kana) }.toSet()) }
            .map { Triple(it[id], it[nameKey], it[kanaKey]) }
        val byName = rows.groupingBy { it.second }.eachCount()
        val byKana = rows.groupingBy { it.third }.eachCount()
        return patients.filter { (byName[keyOf(it.name)] ?: 0) > 1 || (byKana[keyOf(it.kana)] ?: 0) > 1 }.map { it.id }.toSet() + PatientNotations.sharedBy(patients.map { it.id })
    }

    fun idsOf(name: String, birth: LocalDate): List<Long> =
        select(id).where { (nameKey eq keyOf(name)) and (birthDate eq birth) }.limit(2).map { it[id] }
}

object PatientRules {
    private val SPACE = Regex("[\\s\u3000]+")
    private val CLAIM_CHARSET: Charset = Charset.forName("Shift_JIS")

    /** BR-026：印だけでは除外しない。氏名の条件もそろったときだけ除外する */
    fun isExcludedFromClaim(patient: Patient): Boolean {
        if (!patient.isTest) return false
        val words = patient.name.split(SPACE).filter { it.isNotEmpty() }
        return words.any { it == "テスト" || it == "test" } || words.joinToString("").let { it.isNotEmpty() && it.all(Char::isDigit) }
    }

    /** BR-025：請求に使えない漢字を含むときは、カタカナの読みを使う */
    fun claimName(patient: Patient): String =
        if (CLAIM_CHARSET.newEncoder().canEncode(patient.name)) patient.name else toKatakana(patient.kana)

    fun toKatakana(value: String) = value.map { if (it in 'ぁ'..'ゖ') it + ('ァ' - 'ぁ') else it }.joinToString("")

    fun view(patient: Patient): PatientView = view(listOf(patient)).single()

    fun view(patients: List<Patient>, today: LocalDate = AppClock.today()): List<PatientView> {
        val sameNames = PatientNames.sharedBy(patients)
        val alerts = Precautions.alerts(patients.map { it.id })
        return patients.map { patient ->
            PatientView(
                patient, patient.birthDate?.let { Ages.display(it, patient.diedAt?.toJstDate() ?: today) }, patient.id in sameNames,
                isExcludedFromClaim(patient), claimName(patient), patient.birthDate != null, alerts.getValue(patient.id),
            )
        }
    }
}

class PatientQuery : Query {
    @GraphQLDescription("UC-014：患者一覧。患者番号、氏名、読み、氏名のほかの表記（UC-099）の一部で探せる")
    fun patients(search: String? = null, limit: Int = 100): List<PatientView> {
        val words = search.orEmpty().trim().split(Regex("[\\s\u3000]+")).filter { it.isNotEmpty() }
        val max = limit.coerceIn(1, 1000)
        return PatientRules.view(if (words.isEmpty()) PatientTable.list(max) { Op.TRUE } else PatientTable.getAll(PatientNotations.idsWithWords(words, max)))
    }

    @GraphQLDescription("UC-014：患者画面の基本情報")
    fun patient(id: Long): PatientView = PatientRules.view(PatientTable.get(id))
}

class PatientMutation : Mutation {
    @GraphQLDescription("UC-014：患者を登録する。同姓同名の患者がいれば、返る患者に印が付く")
    fun registerPatient(input: PatientInput): PatientView {
        check(input, 0)
        return PatientRules.view(PatientTable.add(input.toRecord(0)))
    }

    @GraphQLDescription("UC-014：患者の情報を変える")
    fun updatePatient(id: Long, input: PatientInput): PatientView {
        PatientTable.lock(id)
        check(input, id)
        return PatientRules.view(PatientTable.save(input.toRecord(id)))
    }

    private fun check(input: PatientInput, id: Long) = validate {
        check(input.patientNumber.isNotBlank()) { "患者番号を入力してください" }
        check(input.name.isNotBlank()) { "氏名を入力してください" }
        check(input.kana.isNotBlank()) { "読みを入力してください" }
        check(input.birthDate == null || input.birthDate <= AppClock.today()) { "生年月日が未来の日付です" }
        check(input.postalCode == null || POSTAL_CODE.matches(input.postalCode)) { "郵便番号は「100-0001」の形で入力してください" }
        check(input.phoneNumber == null || isPhoneNumber(input.phoneNumber)) { "電話番号の形が正しくありません" }
        check(input.diedAt == null || input.diedAt <= AppClock.now()) { "死亡日時が未来です" }
        check(!PatientTable.exists { (PatientTable.patientNumber eq input.patientNumber) and (PatientTable.id neq id) }) { "同じ患者番号の患者がいます" }
    }

    private companion object {
        val POSTAL_CODE = Regex("[0-9]{3}-?[0-9]{4}")
    }
}
