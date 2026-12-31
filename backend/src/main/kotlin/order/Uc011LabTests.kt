package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.VersionedMaster
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import java.math.BigDecimal
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.eq

data class LabTestInput(
    val name: String,
    val kana: String? = null,
    val formalName: String? = null,
    @GraphQLDescription("17 桁（BR-019）") val jlac10Code: String? = null,
    @GraphQLDescription("検査システムと対応するコード") val testCode: String? = null,
    val parentTestId: Long? = null,
    @GraphQLDescription("医師がオーダーできるか") val isOrderable: Boolean = true,
    @GraphQLDescription("請求する診療行為のコード。空なら請求しない（A2）") val procedureCode: String? = null,
    val isExternal: Boolean = false,
    @GraphQLDescription("検査機関。登録後は変えられない（BR-020）") val laboratoryName: String? = null,
    val resultCategory: String? = null,
    val sortOrder: Int? = null,
    @GraphQLDescription("結果の単位") val unit: String? = null,
    @GraphQLDescription("結果の小数点以下の桁数") val decimalPlaces: Int? = null,
    @GraphQLDescription("基準値。片方だけでもよい（BR-240）") val maleLowerLimit: BigDecimal? = null,
    val maleUpperLimit: BigDecimal? = null,
    val femaleLowerLimit: BigDecimal? = null,
    val femaleUpperLimit: BigDecimal? = null,
    val isClaimable: Boolean = true,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
) {
    internal fun toRecord(from: LocalDate? = validFrom) = LabTestMaster(
        0, institutionId(), name, kana, formalName, jlac10Code, testCode, parentTestId, isOrderable,
        procedureCode?.let { NationalMasterLookup.requireProcedure(it, from ?: AppClock.today()).id },
        isExternal, laboratoryName, resultCategory?.trim()?.ifEmpty { null }, sortOrder, unit?.trim()?.ifEmpty { null }, decimalPlaces,
        maleLowerLimit, maleUpperLimit, femaleLowerLimit, femaleUpperLimit, isClaimable, validFrom, validTo,
    )
}

data class LabTestGroupWithTests(val group: LabTestGroup, val labTests: List<LabTestMaster>)

val labTestMaster = VersionedMaster(
    LabTestMasterTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) },
    key = { listOf(it.name, it.laboratoryName, it.parentTestId) },
    check = { test ->
        check(test.jlac10Code == null || JLAC10.matches(test.jlac10Code), "BR-019") { "JLAC10 は 17 桁にしてください" }
        check(!test.isExternal || !test.laboratoryName.isNullOrBlank()) { "院外検査には検査機関を入力してください" }
        check(test.sortOrder == null || test.sortOrder in 1..9999) { "結果の表示順は 1～9999 で入力してください" }
        check(test.decimalPlaces == null || test.decimalPlaces in 0..5) { "小数点以下の桁数は 0～5 で入力してください" }
        for ((sex, lower, upper) in listOf(Triple("男性", test.maleLowerLimit, test.maleUpperLimit), Triple("女性", test.femaleLowerLimit, test.femaleUpperLimit))) {
            check(lower == null || upper == null || lower <= upper, "BR-240") { "${sex}の基準値の下限が、上限より大きくなっています" }
            check(listOfNotNull(lower, upper).all { it.stripTrailingZeros().scale() <= 4 }, "BR-240") { "基準値は小数 4 桁までにしてください" }
        }
        val parent = test.parentTestId?.let(LabTestMasterTable::get)
        check(parent?.parentTestId == null) { "親項目には、ほかの項目の子を選べません" }
    },
)

private val JLAC10 = Regex("[0-9A-Z]{17}")

class LabTestQuery : Query {
    @GraphQLDescription("UC-011：検査項目。その日（省けば今日）に使えるものだけを返す")
    fun labTests(on: LocalDate? = null, includesAll: Boolean = false, onlyOrderable: Boolean = false): List<LabTestMaster> =
        labTestMaster.list(on, includesAll).filter { it.isOrderable || !onlyOrderable }.sortedBy { it.sortOrder ?: Int.MAX_VALUE }

    @GraphQLDescription("UC-011：検査項目のグループ")
    fun labTestGroups(on: LocalDate? = null): List<LabTestGroupWithTests> {
        val usable = labTestMaster.list(on, false).associateBy { it.id }
        val members = LabTestGroupMemberTable.listAll().groupBy { it.labTestGroupId }
        return LabTestGroupTable.listAll().map { g -> LabTestGroupWithTests(g, members[g.id].orEmpty().mapNotNull { usable[it.labTestMasterId] }) }
    }
}

class LabTestMutation : Mutation {
    @GraphQLDescription("UC-011：検査項目を登録する")
    fun registerLabTest(input: LabTestInput): LabTestMaster {
        requirePermission(MASTER_EDIT)
        return labTestMaster.register(input.toRecord())
    }

    @GraphQLDescription("UC-011 A1、BR-240：検査項目を適用日から変える。元の項目は前日で終わり、過去の結果の名称は変わらない")
    fun changeLabTest(id: Long, effectiveFrom: LocalDate, input: LabTestInput): LabTestMaster {
        requirePermission(MASTER_EDIT)
        val old = LabTestMasterTable.get(id)
        if (old.laboratoryName != input.laboratoryName || old.isExternal != input.isExternal) {
            reject("検査機関は登録後に変えられません。この項目に終了日を設定し、新しい項目を作ってください", "BR-020")
        }
        val new = labTestMaster.change(id, effectiveFrom, input.toRecord(effectiveFrom))
        moveChildren(old, new, effectiveFrom)
        LabTestGroupMemberTable.list { LabTestGroupMemberTable.labTestMasterId eq id }
            .forEach { LabTestGroupMemberTable.save(it.copy(labTestMasterId = new.id)) }
        return new
    }

    @GraphQLDescription("UC-011：検査項目の使用を終える。終了日までは使える")
    fun endLabTest(id: Long, lastDay: LocalDate): LabTestMaster {
        requirePermission(MASTER_EDIT)
        return labTestMaster.end(id, lastDay)
    }

    @GraphQLDescription("UC-011：検査項目のグループを登録する")
    fun registerLabTestGroup(name: String, labTestIds: List<Long>): LabTestGroupWithTests {
        requirePermission(MASTER_EDIT)
        checkGroup(name, labTestIds)
        return saveMembers(LabTestGroupTable.add(LabTestGroup(0, institutionId(), name)), labTestIds)
    }

    @GraphQLDescription("UC-011：検査項目のグループを変える")
    fun updateLabTestGroup(id: Long, name: String, labTestIds: List<Long>): LabTestGroupWithTests {
        requirePermission(MASTER_EDIT)
        checkGroup(name, labTestIds)
        val group = LabTestGroupTable.save(LabTestGroupTable.lock(id).copy(name = name))
        return saveMembers(group, labTestIds)
    }

    private fun checkGroup(name: String, labTestIds: List<Long>) = validate {
        check(name.isNotBlank()) { "グループ名を入力してください" }
        check(labTestIds.isNotEmpty() && labTestIds.distinct().size == labTestIds.size) { "検査項目を重複なく 1 件以上選んでください" }
    }

    private fun saveMembers(group: LabTestGroup, labTestIds: List<Long>): LabTestGroupWithTests {
        LabTestGroupMemberTable.list { LabTestGroupMemberTable.labTestGroupId eq group.id }.forEach { LabTestGroupMemberTable.remove(it.id) }
        val tests = LabTestMasterTable.getAll(labTestIds)
        tests.forEach { LabTestGroupMemberTable.add(LabTestGroupMember(0, group.id, it.id)) }
        return LabTestGroupWithTests(group, tests)
    }

    /** 親が新しくなったら、使用中の子も新しい親の下に作り直す。過去の結果は古い親子のまま残る */
    private fun moveChildren(old: LabTestMaster, new: LabTestMaster, effectiveFrom: LocalDate) {
        LabTestMasterTable.list { LabTestMasterTable.parentTestId eq old.id }
            .filter { it.validTo == null || it.validTo >= effectiveFrom }
            .forEach { child ->
                val isStarted = child.validFrom == null || child.validFrom < effectiveFrom
                if (isStarted) {
                    labTestMaster.change(child.id, effectiveFrom, child.copy(id = 0, parentTestId = new.id))
                } else {
                    LabTestMasterTable.save(child.copy(parentTestId = new.id))
                }
            }
    }
}
