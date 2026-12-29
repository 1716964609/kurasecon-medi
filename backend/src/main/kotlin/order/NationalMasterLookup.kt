package com.sunlightjetrans.henrypoc.order

import com.sunlightjetrans.henrypoc.common.Period
import com.sunlightjetrans.henrypoc.common.reject
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq

/**
 * オーダーで使う国のマスター。コードと日付で選ぶ。
 * 版が「確定」かどうかはレセコンだけが知っているので、ここでは期間だけを見る。会計の計算では、レセコンが確定した版で選び直す（BR-017）。
 */
object NationalMasterLookup {
    fun medicineOn(code: String, date: LocalDate): MedicineMaster? =
        MedicineMasterTable.list { MedicineMasterTable.code eq code }.firstOrNull { date in Period(it.validFrom, it.validTo) }

    fun procedureOn(code: String, date: LocalDate): MedicalProcedureMaster? =
        MedicalProcedureMasterTable.list { MedicalProcedureMasterTable.code eq code }.firstOrNull { date in Period(it.validFrom, it.validTo) }

    fun equipmentOn(code: String, date: LocalDate): EquipmentMaster? =
        EquipmentMasterTable.list { EquipmentMasterTable.code eq code }.firstOrNull { date in Period(it.validFrom, it.validTo) }

    fun requireMedicine(code: String, date: LocalDate) = medicineOn(code, date) ?: reject("$date に有効な薬がない：$code")
    fun requireProcedure(code: String, date: LocalDate) = procedureOn(code, date) ?: reject("$date に有効な診療行為がない：$code")
    fun requireEquipment(code: String, date: LocalDate) = equipmentOn(code, date) ?: reject("$date に有効な器材がない：$code")
}
