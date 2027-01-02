package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.karte.CareEvaluations
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentStatus
import com.sunlightjetrans.kurasecon.medi.karte.ClinicalDocumentTable
import com.sunlightjetrans.kurasecon.medi.karte.Hospitalization
import com.sunlightjetrans.kurasecon.medi.karte.MedicalCategories
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.select

/** 入院の経路。登録する欄は自由に書けるので、語句で見分ける */
enum class AdmissionRoute {
    自宅, 他の医療機関, 介護施設, 院内の転棟, 不明;

    companion object {
        /** 「介護医療院」のように、施設の名前に医療機関の語句が入ることがあるので、施設を先に見る */
        private val WORDS = listOf(介護施設 to listOf("施設", "介護", "ホーム", "老健", "特養"), 他の医療機関 to listOf("病院", "診療所", "医院", "クリニック", "医療機関", "転院"), 自宅 to listOf("自宅", "家庭", "在宅"))

        fun of(source: String?): AdmissionRoute = WORDS.firstOrNull { (_, words) -> words.any { it in source.orEmpty() } }?.first ?: 不明
    }
}

/** 職員に確かめてもらう加算を、記録で分かることで絞るための手がかり（BR-545） */
class AdmissionEvidence(private val stay: Hospitalization, private val catalog: MasterCatalog, private val date: LocalDate) {
    /** 入院の前の月からこの日までに算定した行為の、区分番号 */
    private val sections by lazy {
        val from = stay.admittedOn!!.withDayOfMonth(1).minusMonths(1)
        catalog.proceduresOn(PastCalculations.since(stay.patientId, from, date, NO_ACCOUNTING).codes, date).values.mapNotNull { it.sectionCode }.toSet()
    }

    /** 在宅の管理料か往診を算定しているか、ほかの医療機関から紹介された入院か */
    fun hasHomeCare(): Boolean {
        val route = AdmissionRoute.of(stay.admissionSource)
        val isReferred = route == AdmissionRoute.他の医療機関 || route != AdmissionRoute.介護施設 && !stay.admissionSourceName.isNullOrBlank()
        return isReferred || sections.any { it in HOME_CARE }
    }

    /** 超重症児（者）の判定基準の項目が、医療区分、算定した行為、記録のどれかにあるか */
    fun hasIntensiveCare(evaluations: Map<String, String>): Boolean =
        evaluations[CareEvaluations.TREATMENT].let { it != null && it > LOWEST } || sections.any { it in INTENSIVE_CARE } ||
            MedicalCategories.of(stay.id).any { category -> SearchableText(category.targetCategory).let { text -> WORDS.any { it in text } } } || isBilled() || isWritten()

    private fun isBilled(): Boolean = CalculationUnitTable.join(CostCalendarTable, JoinType.INNER, CalculationUnitTable.costCalendarId, CostCalendarTable.id)
        .join(CalculationItemTable, JoinType.INNER, CalculationUnitTable.id, CalculationItemTable.calculationUnitId)
        .join(MedicalProcedureMasterTable, JoinType.INNER, CalculationItemTable.medicalProcedureMasterId, MedicalProcedureMasterTable.id)
        .select(MedicalProcedureMasterTable.sectionCode).where { (CostCalendarTable.hospitalizationId eq stay.id) and MedicalProcedureMasterTable.sectionCode.isNotNull() }.withDistinct()
        .any { it[MedicalProcedureMasterTable.sectionCode]!! in INTENSIVE_CARE }

    private fun isWritten(): Boolean = ClinicalDocumentTable.select(ClinicalDocumentTable.id).where {
        (ClinicalDocumentTable.hospitalizationId eq stay.id) and (ClinicalDocumentTable.status eq ClinicalDocumentStatus.承認済) and WORDS.map { ClinicalDocumentTable.content contains it }.reduce { all, next -> all or next }
    }.limit(1).any()

    companion object {
        const val ROUTE = "入院の経路"
        const val HOME = "在宅の管理か紹介の記録"
        const val INTENSIVE = "超重症児の判定項目の記録"

        /** 自動で知らせるかどうかだけに使う条件。職員が足した項目では調べない */
        val NAMES = setOf(ROUTE, HOME, INTENSIVE)

        private const val NO_ACCOUNTING = 0L
        private const val LOWEST = "1"

        /** 通知 Ａ２０６（２）の管理料（在宅自己注射を除く）と、往診料 */
        private val HOME_CARE = SectionRanges("C000|C002|C002-2|C003|C102～C121")

        /**
         * 基本診療料の施設基準等の通知 別紙14 の判定スコアの項目。体位交換、全介助での経口摂取、過緊張への対応は、
         * 合わせても 9 点で、準超重症児（者）の 10 点に届かないので、手がかりにしない
         */
        private val INTENSIVE_CARE = SectionRanges("J018|J024|J025|J026～J026-4|J029|J038～J038-2|J042|J043-3～J043-5|J044|J045|J064|J065|J114|J115|J120|G005|G006|K386|K664|K725|K725-2|C102～C107-3|C112|C117|C119")
        private val WORDS = listOf(
            "人工呼吸", "レスピレーター", "NPPV", "CPAP", "気管切開", "気管カニューレ", "気管内挿管", "気管挿管", "エアウェイ", "酸素吸入", "酸素投与", "吸引", "ネブライザ", "中心静脈", "IVH",
            "経管", "経鼻胃管", "胃ろう", "胃瘻", "腸ろう", "腸瘻", "経腸栄養", "腸管栄養", "透析", "腹膜灌流", "導尿", "人工肛門", "ストーマ", "人工膀胱",
        )
    }
}
