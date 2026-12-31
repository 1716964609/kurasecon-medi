package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.Csv
import com.sunlightjetrans.kurasecon.medi.common.CsvImportResult
import com.sunlightjetrans.kurasecon.medi.common.CsvRow
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.Problems
import com.sunlightjetrans.kurasecon.medi.common.VersionedMaster
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.MASTER_EDIT
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.LongColumnType
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager

data class MealItemInput(
    val category: MealItemCategory,
    val name: String,
    @GraphQLDescription("「なし」を表す項目か") val isNone: Boolean = false,
    @GraphQLDescription("特別食加算の対象になる治療食か（BR-263）") val isSpecialDiet: Boolean = false,
    val displayOrder: Int = 0,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
) {
    internal fun toRecord() = MealItem(0, institutionId(), category, name.trim(), isNone, isSpecialDiet, displayOrder, validFrom, validTo)

    internal companion object {
        val HEADERS = listOf("区分", "名称")
        fun from(row: CsvRow) = MealItemInput(
            row.required("区分").let { row.choice("区分", MealItemCategory.entries) ?: MealItemCategory.治療食 }, row.required("名称"), row.flag("なし"), row.flag("特別食加算の対象"),
            row.int("順序") ?: 0, row.date("開始日"), row.date("終了日"),
        )
    }
}

@GraphQLDescription("食事の項目の、上書きできる内容")
data class MealItemChange(
    @GraphQLDescription("変えると、過去の食事オーダーの表示も変わる（BR-252）") val name: String,
    @GraphQLDescription("省けば変えない") val isSpecialDiet: Boolean? = null,
    @GraphQLDescription("省けば変えない") val displayOrder: Int? = null,
)

data class ImagingDeviceInput(
    val name: String,
    val method: ImagingDeviceMethod,
    @GraphQLDescription("性能。CT と MRI では必ず選ぶ（imagingPerformances で選べる値が分かる）") val performance: String? = null,
    @GraphQLDescription("デジタル撮影で、画像を電子媒体に保存するか") val isDigital: Boolean,
    @GraphQLDescription("その性能の点数に必要な届出の略称") val facilityNotation: String? = null,
    val displayOrder: Int = 0,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
) {
    internal fun toRecord() =
        ImagingDevice(0, institutionId(), name.trim(), method, performance?.trim()?.ifEmpty { null }, isDigital, facilityNotation?.trim()?.ifEmpty { null }, displayOrder, validFrom, validTo)

    internal companion object {
        val HEADERS = listOf("名称", "撮影の方法", "デジタル")
        fun from(row: CsvRow) = ImagingDeviceInput(
            row.required("名称"), row.required("撮影の方法").let { row.choice("撮影の方法", ImagingDeviceMethod.entries) ?: ImagingDeviceMethod.単純撮影 }, row.text("性能"),
            row.required("デジタル").let { row.flag("デジタル") }, row.text("必要な届出"), row.int("順序") ?: 0, row.date("開始日"), row.date("終了日"),
        )
    }
}

data class ImagingOptionInput(
    val kind: ImagingOptionKind,
    @GraphQLDescription("どの撮影の方法で使うか。空ならすべて") val method: ImagingDeviceMethod? = null,
    val name: String,
    @GraphQLDescription("写真診断の区分。部位では必ず選ぶ") val diagnosisClass: ImagingOptionDiagnosisClass? = null,
    @GraphQLDescription("同一の部位とみなすまとまりの名前。同じ名前の部位は、枚数をまとめて数える") val partGroup: String? = null,
    @GraphQLDescription("左右があるか") val hasLaterality: Boolean = false,
    val displayOrder: Int = 0,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
) {
    internal fun toRecord() = ImagingOption(0, institutionId(), kind, method, name.trim(), diagnosisClass, partGroup?.trim()?.ifEmpty { null }, hasLaterality, displayOrder, validFrom, validTo)

    internal companion object {
        val HEADERS = listOf("種類", "名称")
        fun from(row: CsvRow) = ImagingOptionInput(
            row.required("種類").let { row.choice("種類", ImagingOptionKind.entries) ?: ImagingOptionKind.条件 }, row.choice("撮影の方法", ImagingDeviceMethod.entries), row.required("名称"),
            row.choice("写真診断の区分", ImagingOptionDiagnosisClass.entries), row.text("同一の部位のまとまり"), row.flag("左右"), row.int("順序") ?: 0, row.date("開始日"), row.date("終了日"),
        )
    }
}

private fun Problems.checkOrder(displayOrder: Int) = check(displayOrder in 0..9999) { "表示の順番は 0～9999 にしてください" }

private fun Problems.checkMeal(item: MealItem) {
    check(!item.isSpecialDiet || (item.category == MealItemCategory.治療食 && !item.isNone), "BR-252") { "特別食加算の対象にできるのは、治療食の項目だけです" }
    checkOrder(item.displayOrder)
}

val mealItemMaster = VersionedMaster(
    MealItemTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) }, key = { it.category to it.name }, check = { checkMeal(it) },
)

val imagingDeviceMaster = VersionedMaster(
    ImagingDeviceTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) },
    check = { device ->
        val performances = ImagingPerformances.of(device.method)
        if (performances.isEmpty()) check(device.performance == null, "BR-253") { "性能を入れるのは、CT と MRI だけです" }
        else check(device.performance in performances, "BR-253") { "${device.method} の性能は ${performances.joinToString("、")} から選んでください" }
        checkOrder(device.displayOrder)
    },
)

val imagingOptionMaster = VersionedMaster(
    ImagingOptionTable, { it.name }, { Period(it.validFrom, it.validTo) }, { r, p -> r.copy(validFrom = p.from, validTo = p.to) }, key = { Triple(it.kind, it.method, it.name) },
    check = { option ->
        if (option.kind == ImagingOptionKind.部位) check(option.diagnosisClass != null, "BR-253") { "部位には、写真診断の区分を選んでください" }
        else check(option.diagnosisClass == null && option.partGroup == null && !option.hasLaterality, "BR-253") { "写真診断の区分、まとまり、左右を入れるのは、部位だけです" }
        checkOrder(option.displayOrder)
    },
)

object MealItems {
    /** 名称は上書きする。過去の食事オーダーの表示も変わる（BR-018 の例外） */
    fun update(id: Long, change: MealItemChange): MealItem {
        val old = MealItemTable.lock(id)
        val new = old.copy(name = change.name.trim(), isSpecialDiet = change.isSpecialDiet ?: old.isSpecialDiet, displayOrder = change.displayOrder ?: old.displayOrder)
        val period = Period(new.validFrom, new.validTo)
        validate {
            check(new.name.isNotEmpty()) { "食事の項目の名称を入力してください" }
            val same = MealItemTable.list { (MealItemTable.name eq new.name) and (MealItemTable.category eq new.category) }
            check(same.none { it.id != id && Period(it.validFrom, it.validTo).overlaps(period) }) { "同じ名称の食事の項目と期間が重なります" }
            checkMeal(new)
        }
        return MealItemTable.save(new)
    }
}

/** 新しい医療機関に、食事の項目、撮影の装置と選択肢の最初の一覧を入れる。中身は V59 の SQL にある */
val addInitialOrderMasters = JobHandler { institution ->
    TransactionManager.current().exec("SELECT add_initial_order_masters(?)", listOf(LongColumnType() to institution)) { it.next() }
}

class MealAndImagingMasterQuery : Query {
    @GraphQLDescription("UC-010、UC-042：食事の項目。その日（省けば今日）に使えるものだけを、表示の順に返す")
    fun mealItems(on: LocalDate? = null, includesAll: Boolean = false, category: MealItemCategory? = null): List<MealItem> =
        mealItemMaster.list(on, includesAll).filter { category == null || it.category == category }.sortedWith(compareBy({ it.category }, { it.displayOrder }, { it.id }))

    @GraphQLDescription("UC-010、UC-040：撮影の装置。その日（省けば今日）に使えるものだけを、表示の順に返す")
    fun imagingDevices(on: LocalDate? = null, includesAll: Boolean = false): List<ImagingDevice> =
        imagingDeviceMaster.list(on, includesAll).sortedWith(compareBy({ it.displayOrder }, { it.id }))

    @GraphQLDescription("UC-010、UC-040：部位、方向、条件。method を渡すと、その撮影の方法で使えるものだけを返す")
    fun imagingOptions(on: LocalDate? = null, includesAll: Boolean = false, kind: ImagingOptionKind? = null, method: ImagingDeviceMethod? = null): List<ImagingOption> =
        imagingOptionMaster.list(on, includesAll).filter { (kind == null || it.kind == kind) && (method == null || it.method == null || it.method == method) }
            .sortedWith(compareBy({ it.kind }, { it.displayOrder }, { it.id }))

    @GraphQLDescription("UC-010：撮影の方法ごとに選べる性能。CT と MRI のほかは空")
    fun imagingPerformances(method: ImagingDeviceMethod): List<String> = ImagingPerformances.of(method)
}

class MealAndImagingMasterMutation : Mutation {
    @GraphQLDescription("UC-010 BR-252：食事の項目を登録する")
    fun registerMealItem(input: MealItemInput): MealItem {
        requirePermission(MASTER_EDIT)
        return mealItemMaster.register(input.toRecord())
    }

    @GraphQLDescription("UC-010 BR-252：食事の項目の名称などを変える。過去の食事オーダーの表示も変わる。過去の表示を残したいときは、新しい項目を足し、古い項目の使用を終える")
    fun updateMealItem(id: Long, input: MealItemChange): MealItem {
        requirePermission(MASTER_EDIT)
        return MealItems.update(id, input)
    }

    @GraphQLDescription("UC-010：食事の項目の使用を終える。終了日までは使える")
    fun endMealItem(id: Long, lastDay: LocalDate): MealItem {
        requirePermission(MASTER_EDIT)
        return mealItemMaster.end(id, lastDay)
    }

    @GraphQLDescription("UC-010 A1：食事の項目を CSV でまとめて登録し、登録できない行を一覧にする。isCheckOnly なら検査だけを行う")
    fun importMealItems(csv: String, isCheckOnly: Boolean = false): CsvImportResult {
        requirePermission(MASTER_EDIT)
        return Csv.import(csv, MealItemInput.HEADERS, isCheckOnly) { mealItemMaster.register(MealItemInput.from(it).toRecord()) }
    }

    @GraphQLDescription("UC-010 BR-253：撮影の装置を登録する")
    fun registerImagingDevice(input: ImagingDeviceInput): ImagingDevice {
        requirePermission(MASTER_EDIT)
        return imagingDeviceMaster.register(input.toRecord())
    }

    @GraphQLDescription("UC-010 BR-018：撮影の装置の内容を、適用日から変える。過去の記録は当時の内容のまま")
    fun changeImagingDevice(id: Long, effectiveFrom: LocalDate, input: ImagingDeviceInput): ImagingDevice {
        requirePermission(MASTER_EDIT)
        return imagingDeviceMaster.change(id, effectiveFrom, input.toRecord())
    }

    @GraphQLDescription("UC-010：撮影の装置の使用を終える。終了日までは使える")
    fun endImagingDevice(id: Long, lastDay: LocalDate): ImagingDevice {
        requirePermission(MASTER_EDIT)
        return imagingDeviceMaster.end(id, lastDay)
    }

    @GraphQLDescription("UC-010 A1：撮影の装置を CSV でまとめて登録し、登録できない行を一覧にする。isCheckOnly なら検査だけを行う")
    fun importImagingDevices(csv: String, isCheckOnly: Boolean = false): CsvImportResult {
        requirePermission(MASTER_EDIT)
        return Csv.import(csv, ImagingDeviceInput.HEADERS, isCheckOnly) { imagingDeviceMaster.register(ImagingDeviceInput.from(it).toRecord()) }
    }

    @GraphQLDescription("UC-010 BR-253：部位、方向、条件の選択肢を登録する")
    fun registerImagingOption(input: ImagingOptionInput): ImagingOption {
        requirePermission(MASTER_EDIT)
        return imagingOptionMaster.register(input.toRecord())
    }

    @GraphQLDescription("UC-010 BR-018：選択肢の内容を、適用日から変える。過去の記録は当時の内容のまま")
    fun changeImagingOption(id: Long, effectiveFrom: LocalDate, input: ImagingOptionInput): ImagingOption {
        requirePermission(MASTER_EDIT)
        return imagingOptionMaster.change(id, effectiveFrom, input.toRecord())
    }

    @GraphQLDescription("UC-010：選択肢の使用を終える。終了日までは使える")
    fun endImagingOption(id: Long, lastDay: LocalDate): ImagingOption {
        requirePermission(MASTER_EDIT)
        return imagingOptionMaster.end(id, lastDay)
    }

    @GraphQLDescription("UC-010 A1：選択肢を CSV でまとめて登録し、登録できない行を一覧にする。isCheckOnly なら検査だけを行う")
    fun importImagingOptions(csv: String, isCheckOnly: Boolean = false): CsvImportResult {
        requirePermission(MASTER_EDIT)
        return Csv.import(csv, ImagingOptionInput.HEADERS, isCheckOnly) { imagingOptionMaster.register(ImagingOptionInput.from(it).toRecord()) }
    }
}
