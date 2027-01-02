package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Timeline
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMaster
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterItemKind
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

val procedureTimeline = Timeline(
    MedicalProcedureMasterTable, { it.code }, { Period(it.validFrom, it.validTo) },
    { r, p -> r.copy(validFrom = p.from ?: LocalDate.EPOCH, validTo = p.to) }, { r, id -> r.copy(id = id) },
)
val medicineTimeline = Timeline(
    MedicineMasterTable, { it.code }, { Period(it.validFrom, it.validTo) },
    { r, p -> r.copy(validFrom = p.from ?: LocalDate.EPOCH, validTo = p.to) }, { r, id -> r.copy(id = id) },
)
val equipmentTimeline = Timeline(
    EquipmentMasterTable, { it.code }, { Period(it.validFrom, it.validTo) },
    { r, p -> r.copy(validFrom = p.from ?: LocalDate.EPOCH, validTo = p.to) }, { r, id -> r.copy(id = id) },
)

/** 一つの版の、読み終えたルール。行為の番号とコード、コードと名前も覚える */
class RuleCache {
    val codes = mutableMapOf<Long, String>()
    val names = mutableMapOf<String, String>()

    /** 届け出た略称の組ごとの、前提となる行為を決めていない加算のルール */
    val standing = mutableMapOf<Set<String>, List<RuleEngine.Rule>>()

    /** 行為のコードごとの、その行為か、その行為を相手にするルール */
    val touching = mutableMapOf<String, List<RuleEngine.Rule>>()
}

/**
 * 計算に使うマスター。「準備中」の版の内容は、施行日を過ぎても使わず、前の内容を使い続ける（BR-017）。
 * [testing] に版を渡すと、その版だけは「準備中」でも使う（UC-009 の照合）。
 */
class MasterCatalog(private val testing: ScoreTableRevision? = null) {
    private val revisions = ScoreTableRevisionTable.listAll()
    private val usable = revisions.filter { it.status == ScoreTableRevisionStatus.確定 || it.id == testing?.id }
    private val unusableDates = revisions.map { it.effectiveFrom }.toSet() - usable.map { it.effectiveFrom }.toSet()

    /** 確定した版のうち、いちばん新しい施行日 */
    val latestEffectiveFrom: LocalDate? = usable.maxOfOrNull { it.effectiveFrom }

    private val hintSettings by lazy { HintSettingTable.listAll() }

    /** その日に使う、手がかりの調整（UC-095）。何日分を調べても、読むのは 1 回だけ */
    fun hintSettingsOn(date: LocalDate) = HintSettings(hintSettings.filter { it.validFrom <= date && (it.validTo == null || date <= it.validTo) })

    /** その日に使う版。同じ施行日の版が複数あるときは、最後に確定したものを使う */
    fun revisionOn(date: LocalDate): ScoreTableRevision? =
        usable.filter { it.effectiveFrom <= date }.maxWithOrNull(compareBy({ it.effectiveFrom }, { it.id == testing?.id }, { it.confirmedAt }, { it.id }))

    private val rules = mutableMapOf<Long, RuleCache>()

    /** 版のルールを、何日分を調べても 1 回だけ読むための入れ物 */
    fun rulesOf(revisionId: Long): RuleCache = rules.getOrPut(revisionId, ::RuleCache)

    private val relations = mutableMapOf<Long, ProcedureRelations>()

    /** その日に使う、一緒に取れない項目などの表。版が持っていなければ、それより前の版のもの。どれも持っていなければ null */
    fun relationsOn(date: LocalDate): ProcedureRelations? {
        val current = revisionOn(date) ?: return null
        val source = if (current.hasRelations) current else usable.filter { it.hasRelations && it.effectiveFrom < current.effectiveFrom }.maxWithOrNull(compareBy({ it.effectiveFrom }, { it.confirmedAt }, { it.id })) ?: return null
        return relations.getOrPut(source.id) { ProcedureRelations(source.id) }
    }

    /** 加算の元になる項目（基本の項目）を持つ区分番号 */
    fun sectionsWithBase(sections: Set<String>): Set<String> =
        MedicalProcedureMasterTable.list { (MedicalProcedureMasterTable.sectionCode inList sections) and (MedicalProcedureMasterTable.itemKind eq MedicalProcedureMasterItemKind.基本) }.mapNotNull { it.sectionCode }.toSet()

    fun procedureOn(code: String, date: LocalDate): MedicalProcedureMaster? = proceduresOn(listOf(code), date)[code]
    fun medicineOn(code: String, date: LocalDate): MedicineMaster? = medicinesOn(listOf(code), date)[code]
    fun equipmentOn(code: String, date: LocalDate): EquipmentMaster? = equipmentOn(listOf(code), date)[code]

    /** 一度読んだ診療行為の、すべての版。計算の間に同じコードを何度も引く */
    private val procedureVersions = mutableMapOf<String, List<MedicalProcedureMaster>>()

    /** コードをまとめて渡す。使えないコードは結果に入らない */
    fun proceduresOn(codes: Collection<String>, date: LocalDate): Map<String, MedicalProcedureMaster> {
        val unread = codes.toSet() - procedureVersions.keys
        if (unread.isNotEmpty()) {
            val found = MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code inList unread }.groupBy { it.code }
            unread.forEach { procedureVersions[it] = found[it].orEmpty() }
        }
        return pickEach(codes.toSet().flatMap(procedureVersions::getValue), date, { it.code }) { Period(it.validFrom, it.validTo) }
    }

    fun medicinesOn(codes: Collection<String>, date: LocalDate): Map<String, MedicineMaster> =
        pickEach(MedicineMasterTable.list { MedicineMasterTable.code inList codes.toSet() }, date, { it.code }) { Period(it.validFrom, it.validTo) }

    fun equipmentOn(codes: Collection<String>, date: LocalDate): Map<String, EquipmentMaster> =
        pickEach(EquipmentMasterTable.list { EquipmentMasterTable.code inList codes.toSet() }, date, { it.code }) { Period(it.validFrom, it.validTo) }

    private fun <R : Any> pickEach(rows: List<R>, date: LocalDate, codeOf: (R) -> String, period: (R) -> Period): Map<String, R> =
        rows.groupBy(codeOf).mapNotNull { (code, versions) -> pick(versions, date, period)?.let { code to it } }.toMap()

    private fun <R> pick(rows: List<R>, date: LocalDate, period: (R) -> Period): R? = rows
        .filter { period(it).from!! <= date && period(it).from !in unusableDates }
        .maxByOrNull { period(it).from!! }
        ?.takeIf { row -> period(row).to.let { it == null || date <= it || it.plusDays(1) in unusableDates } }
}
