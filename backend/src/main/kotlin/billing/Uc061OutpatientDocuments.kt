package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.toJstDate
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitution
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.OutpatientDocumentKind
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import com.sunlightjetrans.kurasecon.medi.karte.Session
import com.sunlightjetrans.kurasecon.medi.karte.SessionTable
import com.sunlightjetrans.kurasecon.medi.karte.StaffTable
import com.sunlightjetrans.kurasecon.medi.karte.outpatientDocumentKinds
import com.sunlightjetrans.kurasecon.medi.order.OrderKind
import com.sunlightjetrans.kurasecon.medi.order.OrderRpDispensing
import com.sunlightjetrans.kurasecon.medi.order.OrderStatus
import com.sunlightjetrans.kurasecon.medi.order.OrderTable
import com.sunlightjetrans.kurasecon.medi.order.OrderView
import com.sunlightjetrans.kurasecon.medi.order.OrderViews
import com.sunlightjetrans.kurasecon.medi.order.Orders
import com.sunlightjetrans.kurasecon.medi.order.Prescription
import com.sunlightjetrans.kurasecon.medi.order.PrescriptionSheet
import com.sunlightjetrans.kurasecon.medi.order.Prescriptions
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq

@GraphQLDescription("帳票に共通する、病院、患者、受診日")
data class DocumentHeader(
    val institutionName: String, val institutionAddress: String, val institutionPhoneNumber: String,
    val patientNumber: String, val patientName: String, val visitedOn: LocalDate, val doctorName: String,
)

data class SectionPoints(@GraphQLDescription("点数表の部（C-025）") val section: String, val points: Int, @GraphQLDescription("労災と自賠責の、金額の項目の額") val feeAmount: BigDecimal = BigDecimal.ZERO)

@GraphQLDescription("保険外の 1 行。特別の料金は、独立した 1 行にする")
data class PrivateLine(val name: String, @GraphQLDescription("税込の額") val amount: BigDecimal, @GraphQLDescription("うち消費税が分かるもの。一部保険外療養は 0") val taxAmount: BigDecimal?)

data class ReceiptDocument(
    val header: DocumentHeader, val issuedOn: LocalDate,
    @GraphQLDescription("保険組合せごとの点数、負担割合、負担額") val charges: List<InsuranceCharge>,
    val sections: List<SectionPoints>, val totalPoints: Int,
    val insuranceAmount: BigDecimal,
    @GraphQLDescription("保険外の費用と、薬の特別の料金") val privateLines: List<PrivateLine>,
    val discountAmount: BigDecimal, val totalAmount: BigDecimal, val paidAmount: BigDecimal, val balance: BigDecimal, val balanceKind: BalanceKind,
    @GraphQLDescription("最後の領収日時") val paidAt: OffsetDateTime?,
)

data class StatementLine(val section: String, @GraphQLDescription("薬には数量を付ける") val names: List<String>, val points: Int, val times: Int, @GraphQLDescription("労災と自賠責の、金額の項目の 1 回の額") val feeAmount: BigDecimal = BigDecimal.ZERO)

@GraphQLDescription("明細書。自己負担が 0 円でも発行する（BR-169）")
data class StatementDocument(val header: DocumentHeader, val lines: List<StatementLine>, val totalPoints: Int, val privateLines: List<PrivateLine>, val insuranceAmount: BigDecimal)

data class DispensedMedicine(val name: String, val dose: String, val usage: String, val amount: String?, val comment: String?)

@GraphQLDescription("薬剤情報と、お薬手帳のシールに載せる内容。院内で渡す薬だけ")
data class MedicineDocument(val header: DocumentHeader, val medicines: List<DispensedMedicine>)

data class OutpatientDocuments(
    @GraphQLDescription("印刷する帳票") val kinds: List<OutpatientDocumentKind>,
    val receipt: ReceiptDocument?, val statement: StatementDocument?,
    @GraphQLDescription("院外の処方箋。麻薬を含む処方箋には、患者の住所と麻薬施用者免許番号が入る") val prescriptions: List<PrescriptionSheet>,
    val medicineInformation: MedicineDocument?, val medicineNotebook: MedicineDocument?,
)

object OutpatientDocumentBuilder {
    /** 点数表の部。診療識別の番号から決める */
    fun sectionOf(category: String): String = when (category.take(1)) {
        "1" -> mapOf("11" to "初・再診料", "12" to "初・再診料", "13" to "医学管理等", "14" to "在宅医療")[category] ?: "その他"
        "2" -> "投薬"
        "3" -> "注射"
        "4" -> "処置"
        "5" -> if (category == "54") "麻酔" else "手術"
        "6" -> if (category == "64") "病理診断" else "検査"
        "7" -> "画像診断"
        "9" -> if (category == "97") "食事療養" else "入院料等"
        else -> "リハビリテーション、精神科専門療法、放射線治療など"
    }

    private fun plain(value: BigDecimal) = value.stripTrailingZeros().toPlainString()

    fun of(session: Session, wanted: List<OutpatientDocumentKind>?): OutpatientDocuments {
        val institution = MedicalInstitutionTable.get(actor().medicalInstitutionId)
        val kinds = (wanted ?: institution.outpatientDocumentKinds).distinct()
        val accounting = OutpatientAccountings.ofSession(session.id)?.let(OutpatientAccountingViews::of)
        val invoice = accounting?.invoice?.takeIf { it.invoice.status == InvoiceStatus.確定済 }
        val needsInvoice = OutpatientDocumentKind.領収書 in kinds || OutpatientDocumentKind.明細書 in kinds
        if (needsInvoice && invoice == null) reject("会計を確定してから印刷してください")
        val header = headerOf(institution, session)
        val orders = OrderTable.list { (OrderTable.sessionId eq session.id) and (OrderTable.kind eq OrderKind.処方) }.filter { it.status !in Orders.CLOSED && it.status != OrderStatus.未承認 }
        val prescriptions = OrderViews.of(orders)
        val medicines = MedicineDocument(header, medicinesOf(prescriptions)).takeIf { it.medicines.isNotEmpty() }
        val outside = prescriptions.filter { view -> (view.content as Prescription).rps.any { it.rp.dispensing == OrderRpDispensing.院外 } }
        return OutpatientDocuments(
            kinds,
            if (OutpatientDocumentKind.領収書 in kinds) receiptOf(header, accounting!!, invoice!!) else null,
            if (OutpatientDocumentKind.明細書 in kinds) statementOf(header, accounting!!, invoice!!) else null,
            if (OutpatientDocumentKind.処方箋 in kinds) Prescriptions.sheets(outside, OutpatientAccountings.accountedInsurance) else emptyList(),
            medicines.takeIf { OutpatientDocumentKind.薬剤情報 in kinds }, medicines.takeIf { OutpatientDocumentKind.お薬手帳のシール in kinds },
        )
    }

    private fun headerOf(institution: MedicalInstitution, session: Session): DocumentHeader {
        val patient = PatientTable.get(session.patientId)
        return DocumentHeader(institution.name, institution.address, institution.phoneNumber, patient.patientNumber, patient.name, session.scheduledAt.toJstDate(), StaffTable.get(session.doctorId).name)
    }

    internal fun insuredUnits(accounting: SessionAccountingView) = accounting.units.filter { it.unit.categoryCode != Categories.NON_INSURED && !it.isCommentOnly && (it.totalPoints != 0 || it.unit.feeAmount.signum() != 0) }

    private fun receiptOf(header: DocumentHeader, accounting: SessionAccountingView, view: InvoiceView): ReceiptDocument {
        val invoice = view.invoice
        val sections = insuredUnits(accounting).groupBy { sectionOf(it.unit.categoryCode) }.map { (section, units) -> SectionPoints(section, units.sumOf { it.totalPoints }, units.fold(BigDecimal.ZERO) { sum, it -> sum + it.unit.feeAmount * BigDecimal(it.unit.times) }) }
        return ReceiptDocument(
            header, invoice.issuedOn, accounting.charges, sections, invoice.totalPoints, invoice.overriddenAmount ?: invoice.insuranceAmount, privateLinesOf(accounting),
            invoice.discountAmount, view.amount, view.paidAmount, view.balance, view.balanceKind, Payments.paymentsOf(invoice.id).lastOrNull { it.amount.signum() > 0 }?.paidAt,
        )
    }

    private fun statementOf(header: DocumentHeader, accounting: SessionAccountingView, view: InvoiceView) = StatementDocument(
        header,
        insuredUnits(accounting).map { unit ->
            val names = unit.items.filter { !it.isExcluded && it.item.commentMasterId == null }.map { if (it.item.medicalProcedureMasterId != null && it.item.quantity.compareTo(BigDecimal.ONE) == 0) it.name else "${it.name} × ${plain(it.item.quantity)}" }
            StatementLine(sectionOf(unit.unit.categoryCode), names, unit.unit.points, unit.unit.times, unit.unit.feeAmount)
        },
        view.invoice.totalPoints, privateLinesOf(accounting), view.invoice.overriddenAmount ?: view.invoice.insuranceAmount,
    )

    private fun privateLinesOf(accounting: SessionAccountingView): List<PrivateLine> {
        val special = accounting.specialCharges.map { PrivateLine("${it.kind}　${it.medicineNames.distinct().joinToString("、")}", it.total, it.taxAmount) }
        val units = accounting.units.filter { it.unit.categoryCode == Categories.NON_INSURED && it.unit.claimType != CalculationUnitClaimType.算定しない }
        val services = ItemMasters.of(units.flatMap { it.items }.map { it.item }).services
        return special + units.flatMap { unit ->
            unit.items.mapNotNull { line ->
                line.item.nonInsuredServiceId?.let { PrivateLine(line.name, Calculators.roundToYen(Calculators.roundToYen(services.getValue(it).priceWithTax) * line.item.quantity * BigDecimal(unit.unit.times)), null) }
            }
        }
    }

    private fun medicinesOf(prescriptions: List<OrderView>): List<DispensedMedicine> = prescriptions.flatMap { (it.content as Prescription).rps }.filter { it.rp.dispensing == OrderRpDispensing.院内 }.flatMap { view ->
        val rp = view.rp
        val amount = if (rp.isAsNeeded) rp.repeatCount?.let { "${it}回分" } else rp.days?.let { "${it}日分" }
        val usage = listOfNotNull(view.usageName, rp.usageNote, rp.bodySite).joinToString("　")
        view.items.filter { it.item.facilityMedicineId != null }.map { DispensedMedicine(it.name, plain(it.item.dose) + it.item.unit, usage, amount, it.item.comment) }
    }
}

class OutpatientDocumentQuery : Query {
    @GraphQLDescription("UC-061 手順 5・6：患者に渡す帳票の内容。種類を省けば、病院の初期設定に従う")
    fun outpatientDocuments(sessionId: Long, kinds: List<OutpatientDocumentKind>? = null): OutpatientDocuments = OutpatientDocumentBuilder.of(SessionTable.get(sessionId), kinds)
}
