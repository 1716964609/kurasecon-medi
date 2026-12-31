package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.NonInsuredService
import com.sunlightjetrans.kurasecon.medi.order.NonInsuredServiceTable
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

data class AutoLiabilityStandardInput(
    val method: AutoLiabilityStandardMethod,
    @GraphQLDescription("技術の 1 点の単価。「自院の単価」だけで入れる") val technicalUnitPrice: BigDecimal? = null,
    @GraphQLDescription("薬剤等の 1 点の単価。「自院の単価」だけで入れる") val medicineUnitPrice: BigDecimal? = null,
    @GraphQLDescription("技術と診察の加算率（%）。「自賠責の基準」だけで入れる（BR-306）") val technicalRatePercent: Int? = null,
    @GraphQLDescription("診断書料。保険外診療マスターの番号") val certificateServiceId: Long,
    @GraphQLDescription("明細書料") val statementServiceId: Long? = null,
    @GraphQLDescription("後遺障害診断書料") val residualCertificateServiceId: Long? = null,
)

@GraphQLDescription("欄の例外。診療行為、特定器材、区分番号のうち、一つだけを入れる")
data class StatementColumnExceptionInput(
    val procedureCode: String? = null, val equipmentCode: String? = null, @GraphQLDescription("その区分のすべての診療行為に当てはまる") val sectionCode: String? = null,
    @GraphQLDescription("技術か薬剤等") val statementColumn: StatementColumn, @GraphQLDescription("根拠となる取り決め") val note: String? = null,
)

data class StatementColumnException(val itemClass: AutoLiabilityItemClass, @GraphQLDescription("診療行為か器材の名称。区分番号では、その番号") val name: String, @GraphQLDescription("コードか区分番号") val code: String)

data class AutoLiabilityStandardView(
    val standard: AutoLiabilityStandard, val certificateService: NonInsuredService, val statementService: NonInsuredService?, val residualCertificateService: NonInsuredService?,
    @GraphQLDescription("登録した職員") val registeredByName: String, val exceptions: List<StatementColumnException>,
)

@GraphQLDescription("検算例を計算した結果（UC-079 手順 6）")
data class StatementExampleResult(
    val number: Int, val description: String,
    @GraphQLDescription("検算例の答え。単価 12 円（5 だけは 11 円 50 銭）、加算率 20% の額") val expected: StatementAmounts,
    @GraphQLDescription("検算例と同じ単価と加算率で、このシステムが計算した額") val actual: StatementAmounts,
    @GraphQLDescription("1 円も違わないか") val isMatched: Boolean,
    @GraphQLDescription("同じ点数と金額を、入力した基準で計算した額") val withStandard: StatementAmounts,
)

object AutoLiabilityStandards {
    fun on(date: LocalDate): AutoLiabilityStandard? = AutoLiabilityStandardTable.list { isValidOn(AutoLiabilityStandardTable.validFrom, AutoLiabilityStandardTable.validTo, date) }.singleOrNull()

    fun view(standards: List<AutoLiabilityStandard>): List<AutoLiabilityStandardView> {
        val services = NonInsuredServiceTable.listByIds(standards.flatMap { listOfNotNull(it.certificateServiceId, it.statementServiceId, it.residualCertificateServiceId) }.toSet())
        val staff = StaffTable.listByIds(standards.map { it.registeredBy }.toSet())
        val classes = AutoLiabilityItemClassTable.list { AutoLiabilityItemClassTable.autoLiabilityStandardId inList standards.map { it.id } }.sortedBy { it.id }
        val procedures = MedicalProcedureMasterTable.listByIds(classes.mapNotNull { it.medicalProcedureMasterId }.toSet())
        val equipment = EquipmentMasterTable.listByIds(classes.mapNotNull { it.equipmentMasterId }.toSet())
        val exceptions = classes.groupBy({ it.autoLiabilityStandardId }) {
            val (name, code) = it.medicalProcedureMasterId?.let(procedures::getValue)?.let { row -> row.name to row.code } ?: it.equipmentMasterId?.let(equipment::getValue)?.let { row -> row.name to row.code } ?: (it.sectionCode!! to it.sectionCode)
            StatementColumnException(it, name, code)
        }
        return standards.map { standard ->
            AutoLiabilityStandardView(
                standard, services.getValue(standard.certificateServiceId), standard.statementServiceId?.let(services::getValue), standard.residualCertificateServiceId?.let(services::getValue),
                staff.getValue(standard.registeredBy).name, exceptions[standard.id].orEmpty(),
            )
        }
    }

    /** 1 点の単価は、自賠責の基準なら自院の課税区分から決める（BR-307） */
    fun recordOf(input: AutoLiabilityStandardInput, from: LocalDate): AutoLiabilityStandard {
        val isStandard = input.method == AutoLiabilityStandardMethod.自賠責の基準
        val rate = input.technicalRatePercent
        validate {
            if (isStandard) {
                check(input.technicalUnitPrice == null && input.medicineUnitPrice == null) { "自賠責の基準では、1 点の単価は課税区分から決まるので、入力できません" }
                check(rate != null) { "加算率を入力してください" }
                if (rate != null && rate !in 0..20) add("加算率は 0% 以上 20% 以下にしてください", "BR-306")
            } else {
                check(rate == null || rate == 0) { "自院の単価では、加算率を使いません" }
                check(input.technicalUnitPrice != null && input.medicineUnitPrice != null) { "技術と薬剤等の、1 点の単価を入力してください" }
                check(listOfNotNull(input.technicalUnitPrice, input.medicineUnitPrice).all { it.signum() > 0 && it <= BigDecimal(9999) && it.stripTrailingZeros().scale() <= 2 }) { "1 点の単価は、0 より大きく 9999 円以下で、1 銭の単位にしてください" }
            }
            val ids = listOfNotNull(input.certificateServiceId, input.statementServiceId, input.residualCertificateServiceId)
            val services = NonInsuredServiceTable.listByIds(ids.toSet())
            check(ids.all { id -> services[id]?.let { from in Period(it.validFrom, it.validTo) } == true }) { "文書料には、$from に使える保険外診療の項目を選んでください" }
        }
        val standardPrice = AccidentPrice.unitPriceOn(MedicalInstitutionTable.get(institutionId()), from)
        return AutoLiabilityStandard(
            0, institutionId(), input.method, input.technicalUnitPrice ?: standardPrice, input.medicineUnitPrice ?: standardPrice, rate ?: 0,
            input.certificateServiceId, input.statementServiceId, input.residualCertificateServiceId, from, null, actor().staffId,
        )
    }

    /** 前の基準は、適用開始日の前日で終える（A3）。同じ開始日の基準は、訂正として置き換える */
    fun register(record: AutoLiabilityStandard): AutoLiabilityStandard {
        serialize("auto-liability-standard:${record.medicalInstitutionId}")
        val existing = AutoLiabilityStandardTable.listAll()
        if (existing.any { it.validFrom > record.validFrom }) reject("${record.validFrom} より後に始まる基準があります。同じ日に使える基準は一つだけです", "BR-305")
        existing.firstOrNull { it.validFrom == record.validFrom }?.let { same ->
            requireUnused(same)
            return AutoLiabilityStandardTable.save(record.copy(id = same.id))
        }
        existing.filter { it.validTo == null || it.validTo >= record.validFrom }.forEach { AutoLiabilityStandardTable.overwrite(it.copy(validTo = record.validFrom.minusDays(1))) }
        return AutoLiabilityStandardTable.add(record).also { new ->
            // 前の基準の例外を引き継ぐ
            val last = existing.maxByOrNull { it.validFrom } ?: return@also
            AutoLiabilityItemClassTable.addAll(AutoLiabilityItemClassTable.list { AutoLiabilityItemClassTable.autoLiabilityStandardId eq last.id }.map { it.copy(id = 0, autoLiabilityStandardId = new.id) })
        }
    }

    /** 明細書に使った基準は、置き換えない（Q-325） */
    private fun requireUnused(standard: AutoLiabilityStandard) {
        val isUsed = AccidentStatementTable.exists { AccidentStatementTable.autoLiabilityStandardId eq standard.id }
        if (isUsed) reject("${standard.validFrom} からの基準は、すでに明細書に使っています。別の適用開始日で登録してください", "BR-305")
    }

    fun setExceptions(standard: AutoLiabilityStandard, inputs: List<StatementColumnExceptionInput>) {
        val date = maxOf(standard.validFrom, minOf(AppClock.today(), standard.validTo ?: LocalDate.MAX))
        val catalog = MasterCatalog()
        val procedures = catalog.proceduresOn(inputs.mapNotNull { it.procedureCode }, date)
        val equipment = catalog.equipmentOn(inputs.mapNotNull { it.equipmentCode }, date)
        validate {
            for (input in inputs) {
                val given = listOfNotNull(input.procedureCode, input.equipmentCode, input.sectionCode?.trim()?.ifEmpty { null })
                check(given.size == 1) { "診療行為、特定器材、区分番号のうち、一つだけを選んでください" }
                check((input.procedureCode == null || input.procedureCode in procedures) && (input.equipmentCode == null || input.equipmentCode in equipment)) { "$date に使えないコードです：${given.firstOrNull()}" }
                if (input.statementColumn != StatementColumn.技術 && input.statementColumn != StatementColumn.薬剤等) add("点数の項目の欄は、技術か薬剤等にしてください", "BR-308")
                check((input.note?.length ?: 0) <= 300) { "根拠となる取り決めは 300 文字までにしてください" }
            }
            check(inputs.distinctBy { Triple(it.procedureCode, it.equipmentCode, it.sectionCode?.trim()) }.size == inputs.size) { "同じ項目の例外が二つあります" }
        }
        AutoLiabilityItemClassTable.list { AutoLiabilityItemClassTable.autoLiabilityStandardId eq standard.id }.forEach { AutoLiabilityItemClassTable.remove(it.id) }
        AutoLiabilityItemClassTable.addAll(inputs.map {
            AutoLiabilityItemClass(0, standard.id, it.procedureCode?.let(procedures::getValue)?.id, it.equipmentCode?.let(equipment::getValue)?.id, it.sectionCode?.trim()?.ifEmpty { null }, it.statementColumn, it.note?.trim()?.ifEmpty { null })
        })
    }
}

class AutoLiabilityStandardQuery : Query {
    @GraphQLDescription("UC-079：自院の自賠責の計算基準。すべての期間を、新しい順に返す")
    fun autoLiabilityStandards(): List<AutoLiabilityStandardView> = AutoLiabilityStandards.view(AutoLiabilityStandardTable.listAll().sortedByDescending { it.validFrom })

    @GraphQLDescription("UC-079 手順 6：検算例を計算し、答えと比べる。保存する前の基準で計算した額も返す")
    fun verifyAutoLiabilityStandard(input: AutoLiabilityStandardInput, effectiveFrom: LocalDate? = null): List<StatementExampleResult> {
        val rates = StatementRates(AutoLiabilityStandards.recordOf(input, effectiveFrom ?: AppClock.today()))
        return StatementExample.ALL.map {
            val actual = it.calculate(it.rates)
            StatementExampleResult(it.number, it.description, it.expected, actual, actual == it.expected, it.calculate(rates))
        }
    }
}

class AutoLiabilityStandardMutation : Mutation {
    @GraphQLDescription("UC-079：計算基準を登録する。前の基準は前日で終わり、欄の例外は引き継ぐ")
    fun registerAutoLiabilityStandard(effectiveFrom: LocalDate, input: AutoLiabilityStandardInput): AutoLiabilityStandardView {
        requirePermission(MASTER_EDIT)
        return AutoLiabilityStandards.view(listOf(AutoLiabilityStandards.register(AutoLiabilityStandards.recordOf(input, effectiveFrom)))).single()
    }

    @GraphQLDescription("UC-079 手順 5：欄の例外を、渡したものに入れ替える")
    fun setStatementColumnExceptions(standardId: Long, exceptions: List<StatementColumnExceptionInput>): AutoLiabilityStandardView {
        requirePermission(MASTER_EDIT)
        val standard = AutoLiabilityStandardTable.lock(standardId)
        AutoLiabilityStandards.setExceptions(standard, exceptions)
        return AutoLiabilityStandards.view(listOf(standard)).single()
    }
}
