package com.sunlightjetrans.kurasecon.medi.order

import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.reject
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.inList

/**
 * オーダーで使う国のマスター。コードと日付で選ぶ。
 * 版が「確定」かどうかはレセコンだけが知っているので、ここでは期間だけを見る。会計の計算では、レセコンが確定した版で選び直す（BR-017）。
 */
object NationalMasterLookup {
    /** 一覧やオーダーの明細では、コードをまとめて渡す */
    fun medicinesOn(codes: Collection<String>, date: LocalDate): Map<String, MedicineMaster> = MedicineMasterTable.list {
        (MedicineMasterTable.code inList codes.toSet()) and isValidOn(MedicineMasterTable.validFrom, MedicineMasterTable.validTo, date)
    }.associateBy { it.code }

    fun proceduresOn(codes: Collection<String>, date: LocalDate): Map<String, MedicalProcedureMaster> = MedicalProcedureMasterTable.list {
        (MedicalProcedureMasterTable.code inList codes.toSet()) and isValidOn(MedicalProcedureMasterTable.validFrom, MedicalProcedureMasterTable.validTo, date)
    }.associateBy { it.code }

    fun equipmentOn(codes: Collection<String>, date: LocalDate): Map<String, EquipmentMaster> = EquipmentMasterTable.list {
        (EquipmentMasterTable.code inList codes.toSet()) and isValidOn(EquipmentMasterTable.validFrom, EquipmentMasterTable.validTo, date)
    }.associateBy { it.code }

    fun medicineOn(code: String, date: LocalDate): MedicineMaster? =
        medicinesOn(listOf(code), date)[code]

    fun procedureOn(code: String, date: LocalDate): MedicalProcedureMaster? =
        proceduresOn(listOf(code), date)[code]

    fun equipmentOn(code: String, date: LocalDate): EquipmentMaster? =
        equipmentOn(listOf(code), date)[code]

    fun requireMedicine(code: String, date: LocalDate) = medicineOn(code, date) ?: reject("$date に有効な薬がありません：$code")
    fun requireProcedure(code: String, date: LocalDate) = procedureOn(code, date) ?: reject("$date に有効な診療行為がありません：$code")
    fun requireEquipment(code: String, date: LocalDate) = equipmentOn(code, date) ?: reject("$date に有効な器材がありません：$code")
}
