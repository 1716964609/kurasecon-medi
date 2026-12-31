package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Csv
import com.sunlightjetrans.kurasecon.medi.common.CsvImportResult
import com.sunlightjetrans.kurasecon.medi.common.CsvRow
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.VersionedMaster
import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.or

data class NonInsuredServiceInput(
    val name: String,
    val category: String? = null,
    val selectiveKind: NonInsuredServiceSelectiveKind? = null,
    @GraphQLDescription("文書による同意が必要か") val needsConsent: Boolean = false,
    @GraphQLDescription("院内とウェブサイトに掲示済みか") val isPosted: Boolean = false,
    @GraphQLDescription("税込金額。1 円未満は四捨五入する") val priceWithTax: BigDecimal,
    @GraphQLDescription("税率（0、8、10）") val taxRate: Int,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
) {
    internal fun toRecord() = NonInsuredService(
        0, institutionId(), name, category, selectiveKind, needsConsent, isPosted, priceWithTax.setScale(0, RoundingMode.HALF_UP), taxRate, validFrom, validTo,
    )

    internal companion object {
        val HEADERS = listOf("名称", "税込金額", "税率")
        fun from(row: CsvRow) = NonInsuredServiceInput(
            row.required("名称"), row.text("分類"), row.choice("保険外併用療養費の種類", NonInsuredServiceSelectiveKind.entries), row.flag("同意が必要"),
            row.flag("掲示済み"), row.required("税込金額").let { row.decimal("税込金額") ?: BigDecimal.ZERO },
            row.required("税率").let { row.int("税率") ?: 0 }, row.date("開始日"), row.date("終了日"),
        )
    }
}

data class FacilityMedicineInput(
    @GraphQLDescription("国のマスターのコード") val medicineCode: String,
    @GraphQLDescription("院内での名称") val name: String,
    val kana: String? = null,
    val searchKeyword: String? = null,
    @GraphQLDescription("選択できる剤形。複数あるときは「、」で区切る") val dosageForms: String,
    val unit: String,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
    @GraphQLDescription("血液製剤の種類。血液製剤のときは、次の三つも必ず入れる（BR-254）") val bloodKind: FacilityMedicineBloodKind? = null,
    @GraphQLDescription("1 袋の単位数") val bloodUnitsPerBag: Int? = null,
    @GraphQLDescription("1 袋の容量（mL）") val bloodVolumeMl: Int? = null,
    @GraphQLDescription("1 袋の原材料になった血液の量（mL）") val bloodSourceVolumeMl: Int? = null,
) {
    internal fun toRecord(from: LocalDate? = validFrom): FacilityMedicine {
        val medicine = NationalMasterLookup.requireMedicine(medicineCode, from ?: AppClock.today())
        return FacilityMedicine(
            0, institutionId(), medicine.id, name, kana, searchKeyword, dosageForms, unit, validFrom, validTo, bloodKind, bloodUnitsPerBag, bloodVolumeMl, bloodSourceVolumeMl,
        )
    }

    internal companion object {
        val HEADERS = listOf("医薬品コード", "名称", "剤形", "単位")
        fun from(row: CsvRow) = FacilityMedicineInput(
            row.required("医薬品コード"), row.required("名称"), row.text("読み"), row.text("検索キーワード"), row.required("剤形"), row.required("単位"),
            row.date("開始日"), row.date("終了日"), row.choice("血液製剤の種類", FacilityMedicineBloodKind.entries), row.int("1 袋の単位数"), row.int("1 袋の容量"), row.int("1 袋の原材料の量"),
        )
    }
}

data class DosageUsageInput(
    @GraphQLDescription("用法（例：「1 日 3 回毎食後」）") val name: String,
    @GraphQLDescription("頓用かどうか") val isAsNeeded: Boolean = false,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
) {
    internal fun toRecord() = DosageUsage(0, institutionId(), name, isAsNeeded, validFrom, validTo)

    internal companion object {
        val HEADERS = listOf("名称", "頓用")
        fun from(row: CsvRow) = DosageUsageInput(row.required("名称"), row.flag("頓用"), row.date("開始日"), row.date("終了日"))
    }
}

val nonInsuredServiceMaster = VersionedMaster(
    NonInsuredServiceTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) },
    check = { check(it.taxRate in setOf(0, 8, 10)) { "税率は 0、8、10 のどれかにしてください" } },
)

val facilityMedicineMaster = VersionedMaster(
    FacilityMedicineTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) },
    check = {
        check(it.unit.isNotBlank()) { "単位を入力してください" }
        val forms = MedicineMasterDosageForm.entries.map { form -> form.name }
        check(it.dosageForms.split("、").all { form -> form in forms }) { "剤形は ${forms.joinToString("、")} から選んでください" }
        val bag = listOf(it.bloodUnitsPerBag, it.bloodVolumeMl, it.bloodSourceVolumeMl)
        if (it.bloodKind == null) check(bag.all { value -> value == null }, "BR-254") { "1 袋の単位数、容量、原材料の量は、血液製剤だけに入れてください" }
        else check(bag.all { value -> value != null && value > 0 }, "BR-254") { "血液製剤には、1 袋の単位数、容量、原材料になった血液の量を入れてください" }
    },
)

val dosageUsageMaster = VersionedMaster(
    DosageUsageTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) },
)

data class UsableMedicine(
    val facilityMedicine: FacilityMedicine,
    @GraphQLDescription("その日の国のマスターの内容。廃止された薬では、最後の版の内容") val medicine: MedicineMaster,
    @GraphQLDescription("その日に使えるか。期間の外の採用薬と、国のマスターで廃止された薬では false") val isUsable: Boolean = true,
)

object FacilityMedicines {
    private fun matching(search: String?): Op<Boolean> =
        if (search.isNullOrBlank()) Op.TRUE
        else (FacilityMedicineTable.name contains search) or (FacilityMedicineTable.kana contains search) or (FacilityMedicineTable.searchKeyword contains search)

    fun usable(date: LocalDate, search: String?): List<UsableMedicine> {
        val usable = facilityMedicineMaster.usableOn(date) { matching(search) }
        val codes = MedicineMasterTable.listByIds(usable.map { it.medicineMasterId }).mapValues { it.value.code }
        val medicines = NationalMasterLookup.medicinesOn(codes.values, date)
        return usable.mapNotNull { m -> medicines[codes[m.medicineMasterId]]?.let { UsableMedicine(m, it) } }
    }

    /** 終わったもの、これから始まるもの、国のマスターで廃止された薬も含める。使えるかどうかは [date] で決める */
    fun all(date: LocalDate, search: String?): List<UsableMedicine> {
        val all = FacilityMedicineTable.list { matching(search) }
        val codes = MedicineMasterTable.listByIds(all.map { it.medicineMasterId }).mapValues { it.value.code }
        val current = NationalMasterLookup.medicinesOn(codes.values, date)
        val rest = codes.values.toSet() - current.keys
        val last = MedicineMasterTable.list { MedicineMasterTable.code inList rest }.groupBy { it.code }.mapValues { (_, versions) -> versions.maxWith(compareBy({ it.validFrom }, { it.id })) }
        return all.map { m ->
            val code = codes.getValue(m.medicineMasterId)
            UsableMedicine(m, current[code] ?: last.getValue(code), code in current && date in Period(m.validFrom, m.validTo))
        }
    }
}

class HospitalOrderMasterQuery : Query {
    @GraphQLDescription("UC-010：保険外診療。その日（省けば今日）に使えるものだけを返す")
    fun nonInsuredServices(on: LocalDate? = null, includesAll: Boolean = false): List<NonInsuredService> = nonInsuredServiceMaster.list(on, includesAll)

    @GraphQLDescription("UC-010：用法。その日（省けば今日）に使えるものだけを返す")
    fun dosageUsages(on: LocalDate? = null, includesAll: Boolean = false): List<DosageUsage> = dosageUsageMaster.list(on, includesAll)

    @GraphQLDescription("UC-010：採用薬。院内の名称、読み、キーワードで探せる。国のマスターで廃止された薬は返さない。includesAll なら、終わったもの、これから始まるもの、廃止された薬も返し、isUsable で示す")
    fun facilityMedicines(on: LocalDate? = null, search: String? = null, includesAll: Boolean = false): List<UsableMedicine> =
        (on ?: AppClock.today()).let { if (includesAll) FacilityMedicines.all(it, search) else FacilityMedicines.usable(it, search) }
}

class HospitalOrderMasterMutation : Mutation {
    @GraphQLDescription("UC-010：保険外診療を登録する")
    fun registerNonInsuredService(input: NonInsuredServiceInput): NonInsuredService {
        requirePermission(MASTER_EDIT)
        return nonInsuredServiceMaster.register(input.toRecord())
    }

    @GraphQLDescription("UC-010 BR-018：保険外診療の内容を、適用日から変える。過去の記録は当時の内容のまま")
    fun changeNonInsuredService(id: Long, effectiveFrom: LocalDate, input: NonInsuredServiceInput): NonInsuredService {
        requirePermission(MASTER_EDIT)
        return nonInsuredServiceMaster.change(id, effectiveFrom, input.toRecord())
    }

    @GraphQLDescription("UC-010：保険外診療の使用を終える。終了日までは使える")
    fun endNonInsuredService(id: Long, lastDay: LocalDate): NonInsuredService {
        requirePermission(MASTER_EDIT)
        return nonInsuredServiceMaster.end(id, lastDay)
    }

    @GraphQLDescription("UC-010 A1：保険外診療を CSV でまとめて登録し、登録できない行を一覧にする。isCheckOnly なら検査だけを行う")
    fun importNonInsuredServices(csv: String, isCheckOnly: Boolean = false): CsvImportResult {
        requirePermission(MASTER_EDIT)
        return Csv.import(csv, NonInsuredServiceInput.HEADERS, isCheckOnly) { nonInsuredServiceMaster.register(NonInsuredServiceInput.from(it).toRecord()) }
    }

    @GraphQLDescription("UC-010：採用薬を登録する")
    fun registerFacilityMedicine(input: FacilityMedicineInput): FacilityMedicine {
        requirePermission(MASTER_EDIT)
        return facilityMedicineMaster.register(input.toRecord())
    }

    @GraphQLDescription("UC-010 BR-018：採用薬の内容を、適用日から変える。過去の記録は当時の内容のまま")
    fun changeFacilityMedicine(id: Long, effectiveFrom: LocalDate, input: FacilityMedicineInput): FacilityMedicine {
        requirePermission(MASTER_EDIT)
        return facilityMedicineMaster.change(id, effectiveFrom, input.toRecord(effectiveFrom))
    }

    @GraphQLDescription("UC-010：採用薬の使用を終える。終了日までは使える")
    fun endFacilityMedicine(id: Long, lastDay: LocalDate): FacilityMedicine {
        requirePermission(MASTER_EDIT)
        return facilityMedicineMaster.end(id, lastDay)
    }

    @GraphQLDescription("UC-010 A1：採用薬を CSV でまとめて登録し、登録できない行を一覧にする。isCheckOnly なら検査だけを行う")
    fun importFacilityMedicines(csv: String, isCheckOnly: Boolean = false): CsvImportResult {
        requirePermission(MASTER_EDIT)
        return Csv.import(csv, FacilityMedicineInput.HEADERS, isCheckOnly) { facilityMedicineMaster.register(FacilityMedicineInput.from(it).toRecord()) }
    }

    @GraphQLDescription("UC-010：用法を登録する")
    fun registerDosageUsage(input: DosageUsageInput): DosageUsage {
        requirePermission(MASTER_EDIT)
        return dosageUsageMaster.register(input.toRecord())
    }

    @GraphQLDescription("UC-010 BR-018：用法の内容を、適用日から変える。過去の記録は当時の内容のまま")
    fun changeDosageUsage(id: Long, effectiveFrom: LocalDate, input: DosageUsageInput): DosageUsage {
        requirePermission(MASTER_EDIT)
        return dosageUsageMaster.change(id, effectiveFrom, input.toRecord())
    }

    @GraphQLDescription("UC-010：用法の使用を終える。終了日までは使える")
    fun endDosageUsage(id: Long, lastDay: LocalDate): DosageUsage {
        requirePermission(MASTER_EDIT)
        return dosageUsageMaster.end(id, lastDay)
    }

    @GraphQLDescription("UC-010 A1：用法を CSV でまとめて登録し、登録できない行を一覧にする。isCheckOnly なら検査だけを行う")
    fun importDosageUsages(csv: String, isCheckOnly: Boolean = false): CsvImportResult {
        requirePermission(MASTER_EDIT)
        return Csv.import(csv, DosageUsageInput.HEADERS, isCheckOnly) { dosageUsageMaster.register(DosageUsageInput.from(it).toRecord()) }
    }
}
