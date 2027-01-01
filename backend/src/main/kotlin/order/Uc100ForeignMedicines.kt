package com.sunlightjetrans.kurasecon.medi.order

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.get
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.AiDesk
import com.sunlightjetrans.kurasecon.medi.karte.AiSource
import com.sunlightjetrans.kurasecon.medi.karte.ForeignMedicineReadingResult
import com.sunlightjetrans.kurasecon.medi.karte.PatientAllergy
import com.sunlightjetrans.kurasecon.medi.karte.PatientFileTable
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Precautions
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.select

data class ForeignMedicineView(
    val medicine: ForeignMedicine,
    val ingredients: List<ForeignMedicineIngredient>,
    @GraphQLDescription("確かめてから 1 年を過ぎた（BR-465）") val needsReview: Boolean,
)

data class IngredientMatch(
    val ingredientName: String,
    val facilityMedicineId: Long?,
    @GraphQLDescription("同じ成分の採用薬。なければ空") val facilityMedicineName: String?,
    @GraphQLDescription("この採用薬を含む、有効な処方と注射") val currentOrders: List<String>,
    @GraphQLDescription("名前が同じアレルギーの登録") val allergyNames: List<String>,
)

data class PatientForeignMedicineView(
    val record: PatientForeignMedicine,
    @GraphQLDescription("「確認済」になるまで空。確かめていない成分は出さない") val medicine: ForeignMedicineView?,
    @GraphQLDescription("成分ごとの、同じ成分の採用薬、今の処方、アレルギー（手順 8）。「確認済」になるまで空") val matches: List<IngredientMatch>,
)

data class ForeignMedicineReading(
    val result: ForeignMedicineReadingResult,
    @GraphQLDescription("読んだ文字。1 行ずつ") val lines: List<String>,
    @GraphQLDescription("読んだ文字にあるものだけを入れる。想像で埋めない（A1）") val candidate: ForeignMedicineCandidate,
    @GraphQLDescription("承認番号が同じ、辞書の薬（手順 4）") val known: ForeignMedicineView?,
    @GraphQLDescription("写真を読んだときだけ入る") val madeBy: AiSource? = null,
)

data class PatientForeignMedicineInput(val photoFileId: Long? = null, val readText: String? = null, val usageByPatient: String? = null)

data class ForeignMedicineIngredientInput(val name: String, val strength: String? = null, val facilityMedicineId: Long? = null)

data class ForeignMedicineInput(
    @GraphQLDescription("辞書の薬を直すときに渡す") val foreignMedicineId: Long? = null,
    val country: String,
    val name: String,
    val genericName: String? = null,
    val approvalNumber: String? = null,
    val dosageForm: String? = null,
    val isTraditional: Boolean,
    val sourceName: String,
    val sourceUrl: String? = null,
    val ingredients: List<ForeignMedicineIngredientInput>,
)

private fun String?.clean() = this?.trim()?.ifEmpty { null }

/** 院内の辞書 */
object ForeignMedicines {
    private const val LIMIT = 50
    private const val YEARS_UNTIL_REVIEW = 1L

    fun view(medicines: List<ForeignMedicine>): List<ForeignMedicineView> {
        if (medicines.isEmpty()) return emptyList()
        val ingredients = ForeignMedicineIngredientTable.list { ForeignMedicineIngredientTable.foreignMedicineId inList medicines.map { it.id } }
        val names = FacilityMedicineTable.listByIds(ingredients.mapNotNull { it.facilityMedicineId }).mapValues { it.value.name }
        val byMedicine = ingredients.map { it.copy(facilityMedicineName = names[it.facilityMedicineId]) }.groupBy { it.foreignMedicineId }
        return medicines.map { ForeignMedicineView(it, byMedicine[it.id].orEmpty(), it.checkedOn.plusYears(YEARS_UNTIL_REVIEW) < AppClock.today()) }
    }

    fun search(word: String): List<ForeignMedicine> {
        val text = word.trim()
        val ofIngredient = ForeignMedicineIngredientTable.select(ForeignMedicineIngredientTable.foreignMedicineId).where { ForeignMedicineIngredientTable.name contains text }
        return ForeignMedicineTable.list(LIMIT) {
            (ForeignMedicineTable.name contains text) or (ForeignMedicineTable.genericName contains text) or (ForeignMedicineTable.approvalNumber contains (ForeignMedicineText.approvalNumberOf(text) ?: text)) or
                (ForeignMedicineTable.id inSubQuery ofIngredient)
        }
    }

    fun ofApproval(country: String, approvalNumber: String): ForeignMedicine? =
        ForeignMedicineTable.list { (ForeignMedicineTable.country eq country) and (ForeignMedicineTable.approvalNumber eq approvalNumber) }.singleOrNull()

    /** 薬剤師が確かめた内容を、辞書に残す（BR-464） */
    fun save(input: ForeignMedicineInput): ForeignMedicine {
        val old = input.foreignMedicineId?.let(ForeignMedicineTable::lock)
        val country = input.country.trim()
        val approval = input.approvalNumber.clean()?.let { ForeignMedicineText.approvalNumberOf(it) ?: it }
        val ingredients = input.ingredients.map { ForeignMedicineIngredientInput(it.name.trim(), it.strength.clean(), it.facilityMedicineId) }
        validate {
            check(country.isNotEmpty()) { "国と地域を入力してください" }
            check(input.name.isNotBlank()) { "箱に書かれた商品名を入力してください" }
            check(input.sourceName.isNotBlank(), "BR-464") { "成分を確かめた資料の名前を入力してください" }
            check(input.sourceUrl.clean()?.let(WEB_ADDRESS::matches) ?: true, "BR-464") { "資料の URL は、http:// か https:// で始まる形で入力してください" }
            check(ingredients.isNotEmpty() && ingredients.none { it.name.isEmpty() }) { "成分の名前を入力してください。分からないときは「成分不明」にしてください" }
            check(ingredients.map { it.name.lowercase() }.toSet().size == ingredients.size) { "同じ成分が二つ以上あります" }
            // 番号が違えば別の薬なので、ほかの患者の記録を書き換えないように、新しく登録する
            check(old == null || (old.country == country && (old.approvalNumber == null || old.approvalNumber == approval)), "BR-461") { "国か承認番号が、辞書の薬と違います。別の薬として登録してください" }
            check(approval == null || ofApproval(country, approval).let { it == null || it.id == old?.id }, "BR-461") { "同じ承認番号の薬が、院内の辞書にあります。その薬を選んでください" }
        }
        FacilityMedicineTable.getAll(ingredients.mapNotNull { it.facilityMedicineId }.distinct())
        val record = ForeignMedicine(
            old?.id ?: 0, institutionId(), country, input.name.trim(), input.genericName.clean(), approval, input.dosageForm.clean(), input.isTraditional, input.sourceName.trim(), input.sourceUrl.clean(), actor().staffId, AppClock.today(),
        )
        val saved = if (old == null) ForeignMedicineTable.add(record) else ForeignMedicineTable.save(record)
        if (old != null) ForeignMedicineIngredientTable.deleteWhere { foreignMedicineId eq old.id }
        ForeignMedicineIngredientTable.addAll(ingredients.map { ForeignMedicineIngredient(0, saved.id, it.name, it.strength, it.facilityMedicineId) })
        return saved
    }

    private val WEB_ADDRESS = Regex("https?://\\S+")
}

/** 同じ成分のものを並べるだけで、良し悪しは書かない（BR-466） */
private object IngredientMatches {
    private val DAY = DateTimeFormatter.ofPattern("yy/MM/dd")

    /** 国のマスターのコードごとの、有効な処方と注射。施設薬剤の内容を変えて番号が変わっても、同じ薬として見つける */
    private fun currentOrders(patientId: Long): Map<Long, List<String>> {
        val today = AppClock.today()
        val orders = listOf(OrderKind.処方, OrderKind.注射).flatMap { PatientOrderHistory.active(patientId, it, today) }.associateBy { it.id }
        if (orders.isEmpty()) return emptyMap()
        val rps = OrderRpTable.list { OrderRpTable.orderId inList orders.keys }.filter { it.discontinuedFrom == null || it.discontinuedFrom > today }.associateBy { it.id }
        val items = if (rps.isEmpty()) emptyList() else OrderRpItemTable.list { OrderRpItemTable.orderRpId inList rps.keys }
        val medicines = FacilityMedicineTable.listByIds(items.mapNotNull { it.facilityMedicineId })
        return items.mapNotNull { item ->
            val medicine = medicines[item.facilityMedicineId] ?: return@mapNotNull null
            val order = orders.getValue(rps.getValue(item.orderRpId).orderId)
            medicine.medicineMasterId to "${order.kind} ${order.startDate?.format(DAY) ?: "日付未定"} ${medicine.name}"
        }.groupBy({ it.first }, { it.second }).mapValues { it.value.distinct() }
    }

    private fun codesOf(masterIds: Collection<Long>): Map<Long, String> = MedicineMasterTable.listByIds(masterIds).mapValues { it.value.code }

    fun of(patientId: Long, medicines: List<ForeignMedicineView>): Map<Long, List<IngredientMatch>> {
        if (medicines.isEmpty()) return emptyMap()
        val linked = FacilityMedicineTable.listByIds(medicines.flatMap { it.ingredients }.mapNotNull { it.facilityMedicineId })
        val orders = currentOrders(patientId)
        val codes = codesOf(linked.values.map { it.medicineMasterId } + orders.keys)
        val ordersOfCode = orders.entries.groupBy({ codes[it.key] }, { it.value }).mapValues { it.value.flatten() }
        val allergies = Precautions.allergiesOf(patientId).filter { it.endedOn == null || it.endedOn >= AppClock.today() }
        return medicines.associate { view ->
            view.medicine.id to view.ingredients.map { ingredient ->
                val facility = linked[ingredient.facilityMedicineId]
                val code = facility?.let { codes[it.medicineMasterId] }
                IngredientMatch(ingredient.name, facility?.id, facility?.name, code?.let(ordersOfCode::get).orEmpty(), allergies.filter { it.isSameAs(ingredient.name, facility?.name, code) }.map { it.name }.distinct())
            }
        }
    }

    private fun PatientAllergy.isSameAs(ingredient: String, facilityName: String?, code: String?) =
        listOfNotNull(ingredient, facilityName).any { it.trim().equals(name.trim(), ignoreCase = true) } || (code != null && medicineCode == code)
}

object PatientForeignMedicines {
    fun view(patientId: Long, records: List<PatientForeignMedicine>): List<PatientForeignMedicineView> {
        // 「確認済」になるまで、辞書の内容を見せない（BR-462）
        val checked = records.filter { it.status == PatientForeignMedicineStatus.確認済 }.mapNotNull { it.foreignMedicineId }
        val medicines = ForeignMedicines.view(ForeignMedicineTable.listByIds(checked).values.toList()).associateBy { it.medicine.id }
        val matches = IngredientMatches.of(patientId, medicines.values.toList())
        return records.map { record ->
            val id = record.foreignMedicineId?.takeIf { record.status == PatientForeignMedicineStatus.確認済 }
            PatientForeignMedicineView(record, medicines[id], matches[id].orEmpty())
        }
    }

    fun reading(result: ForeignMedicineReadingResult?, lines: List<String>): ForeignMedicineReading {
        val candidate = ForeignMedicineText.candidateOf(lines)
        val known = if (candidate.country == null || candidate.approvalNumber == null) null else ForeignMedicines.ofApproval(candidate.country, candidate.approvalNumber)
        val judged = result ?: when {
            lines.isEmpty() -> ForeignMedicineReadingResult.読めない
            candidate.name != null && candidate.ingredients.isNotEmpty() -> ForeignMedicineReadingResult.読めた
            else -> ForeignMedicineReadingResult.一部だけ読めた
        }
        return ForeignMedicineReading(judged, lines, candidate, known?.let { ForeignMedicines.view(listOf(it)).single() })
    }

    /** 写真か文字を直したら、患者にもう一度確かめてもらう */
    fun save(patientId: Long, id: Long?, input: PatientForeignMedicineInput): PatientForeignMedicine {
        PatientTable.get(patientId)
        val old = id?.let(PatientForeignMedicineTable::lock)
        if (old != null && old.patientId != patientId) reject("ほかの患者の薬です")
        if (old?.status == PatientForeignMedicineStatus.確認済) reject("薬剤師が確かめた薬は直せません。違う薬のときは、飲み終わりにして、新しく登録してください", "BR-462")
        val photo = input.photoFileId?.let(PatientFileTable::get)
        validate {
            check(photo != null || !input.readText.isNullOrBlank()) { "写真を選ぶか、薬の名前を入力してください" }
            check(photo == null || photo.patientId == patientId) { "写真が、この患者のものではありません" }
            check(photo == null || photo.mimeType.startsWith("image/")) { "薬の写真には、画像を選んでください" }
        }
        val record = PatientForeignMedicine(
            id ?: 0, patientId, null, input.photoFileId, input.readText.clean(), input.usageByPatient.clean(), PatientForeignMedicineStatus.確認待ち, endedOn = old?.endedOn,
        )
        return if (old == null) PatientForeignMedicineTable.add(record) else PatientForeignMedicineTable.save(record)
    }

    fun confirmByPatient(id: Long, usage: String): PatientForeignMedicine {
        val record = lockIn(id, "患者が確かめるのは、「確認待ち」の薬だけです", PatientForeignMedicineStatus.確認待ち, PatientForeignMedicineStatus.患者確認済)
        if (usage.isBlank()) reject("いつ、どれだけ飲んでいるかを入力してください")
        return PatientForeignMedicineTable.save(record.copy(usageByPatient = usage.trim(), status = PatientForeignMedicineStatus.患者確認済, patientConfirmedAt = AppClock.now()))
    }

    fun check(id: Long, input: ForeignMedicineInput): PatientForeignMedicine {
        if (actor().occupation != PHARMACIST) reject("成分を確かめられるのは、薬剤師だけです", "BR-462", ErrorCode.FORBIDDEN)
        val record = lockIn(id, "先に、患者に薬と飲み方を確かめてもらってください", PatientForeignMedicineStatus.患者確認済, PatientForeignMedicineStatus.確認済)
        val medicine = ForeignMedicines.save(input)
        return PatientForeignMedicineTable.save(record.copy(foreignMedicineId = medicine.id, status = PatientForeignMedicineStatus.確認済, checkedBy = actor().staffId, checkedAt = AppClock.now()))
    }

    fun markUnknown(id: Long): PatientForeignMedicine {
        val record = lockIn(id, "薬剤師が確かめた薬は、「成分不明」にできません", PatientForeignMedicineStatus.確認待ち, PatientForeignMedicineStatus.患者確認済, PatientForeignMedicineStatus.成分不明)
        return PatientForeignMedicineTable.save(record.copy(status = PatientForeignMedicineStatus.成分不明))
    }

    fun end(id: Long, endedOn: LocalDate?): PatientForeignMedicine {
        val record = PatientForeignMedicineTable.lock(id)
        if (endedOn != null && endedOn > AppClock.today()) reject("飲み終わった日が未来の日付です")
        return PatientForeignMedicineTable.save(record.copy(endedOn = endedOn))
    }

    fun delete(id: Long) = PatientForeignMedicineTable.remove(lockIn(id, "外せるのは、「確認待ち」の薬だけです", PatientForeignMedicineStatus.確認待ち).id)

    private fun lockIn(id: Long, message: String, vararg statuses: PatientForeignMedicineStatus): PatientForeignMedicine =
        PatientForeignMedicineTable.lock(id).also { if (it.status !in statuses) reject(message, "BR-462") }

    private const val PHARMACIST = "薬剤師"
}

class ForeignMedicineQuery : Query {
    @GraphQLDescription("UC-100：患者の海外の薬。飲み終わったものも含む。新しい順")
    fun patientForeignMedicines(patientId: Long): List<PatientForeignMedicineView> {
        PatientTable.get(patientId)
        return PatientForeignMedicines.view(patientId, PatientForeignMedicineTable.list { PatientForeignMedicineTable.patientId eq patientId }.sortedByDescending { it.id })
    }

    @GraphQLDescription("UC-100 手順 7：登録した文字から、もう一度、候補を作る")
    fun foreignMedicineCandidate(id: Long): ForeignMedicineReading = PatientForeignMedicines.reading(null, ForeignMedicineText.linesOf(PatientForeignMedicineTable.get(id).readText.orEmpty()))

    @GraphQLDescription("UC-100 手順 4：院内の辞書を、商品名、成分、承認番号の一部で探す。50 件まで")
    fun foreignMedicines(search: String): List<ForeignMedicineView> = ForeignMedicines.view(ForeignMedicines.search(search))
}

class ForeignMedicineMutation(private val desk: AiDesk, private val storage: FileStorage) : Mutation {
    @GraphQLDescription("UC-100 手順 3・4：写真の文字を読み、候補を作る。まだ登録しない")
    fun readForeignMedicine(storageKey: String): ForeignMedicineReading {
        desk.requireSafe()
        val file = storage.get(storageKey)
        if (!file.mimeType.startsWith("image/")) reject("薬の写真には、画像を選んでください")
        val (text, source) = desk.readPhoto(storage.open(file).use { it.readAllBytes() }, file.mimeType)
        return PatientForeignMedicines.reading(text.result, text.lines.map { it.trim() }.filter { it.isNotEmpty() }).copy(madeBy = source)
    }

    @GraphQLDescription("UC-100 手順 1～4：「確認待ち」として登録する。id を渡すと直す")
    fun savePatientForeignMedicine(patientId: Long, input: PatientForeignMedicineInput, id: Long? = null): PatientForeignMedicineView = view(PatientForeignMedicines.save(patientId, id, input))

    @GraphQLDescription("UC-100 手順 6：患者が、薬と飲み方を確かめた")
    fun confirmForeignMedicineByPatient(id: Long, usageByPatient: String): PatientForeignMedicineView = view(PatientForeignMedicines.confirmByPatient(id, usageByPatient))

    @GraphQLDescription("UC-100 手順 7：薬剤師が、公式の説明書で成分を確かめる。院内の辞書にも残す")
    fun checkForeignMedicine(id: Long, input: ForeignMedicineInput): PatientForeignMedicineView = view(PatientForeignMedicines.check(id, input))

    @GraphQLDescription("UC-100 A2：確かめられないので「成分不明」にする")
    fun markForeignMedicineUnknown(id: Long): PatientForeignMedicineView = view(PatientForeignMedicines.markUnknown(id))

    @GraphQLDescription("UC-100：飲み終わった日を残す。空にすると、飲んでいることに戻す")
    fun endForeignMedicine(id: Long, endedOn: LocalDate? = null): PatientForeignMedicineView = view(PatientForeignMedicines.end(id, endedOn))

    @GraphQLDescription("UC-100 A3：患者が違うと答えた候補を外す。「確認待ち」だけ")
    fun deletePatientForeignMedicine(id: Long): Boolean {
        PatientForeignMedicines.delete(id)
        return true
    }

    private fun view(record: PatientForeignMedicine) = PatientForeignMedicines.view(record.patientId, listOf(record)).single()
}
