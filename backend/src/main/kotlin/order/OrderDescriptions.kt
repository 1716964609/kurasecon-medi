package com.sunlightjetrans.kurasecon.medi.order

import java.math.BigDecimal

/** オーダーの内容を文章にする。変更の前後の差分に使う */
object OrderDescriptions {
    fun linesOf(view: OrderView): List<String> = with(view.order) {
        listOf("開始日：${startDate ?: "未定"}") + listOfNotNull(endDate?.let { "終了日：$it" }, note?.let { "備考：$it" }, refillCount?.let { "リフィル：$it 回" }) + linesOf(view.content)
    }

    /** 前後で違う行だけを返す。同じなら null */
    fun differences(before: OrderView, after: OrderView): String? {
        val (old, new) = linesOf(before) to linesOf(after)
        return ((old - new.toSet()).map { "削除：$it" } + (new - old.toSet()).map { "追加：$it" }).joinToString("\n").ifEmpty { null }
    }

    /** 患者に伝える、行うものの名前（UC-103） */
    fun namesOf(content: OrderContent): List<String> = when (content) {
        is Prescription -> content.rps.flatMap { rp -> rp.items.map { it.name } }
        is Injection -> content.rps.flatMap { rp -> rp.items.map { it.name } }
        is LabTestContent -> content.items.map { it.labTest.name }
        is PhysiologicalContent -> content.items.map { it.procedure.name }
        is ImagingContent -> listOf(line("${content.detail.modality}", content.detail.bodyPart))
        is RehabilitationContent -> listOf("リハビリ")
        is MealContent -> listOf("食事")
        is AccountingRequestContent -> content.items.map { it.name } + content.undecided.map { it.name }
        is TransfusionContent -> listOf("輸血")
    }.distinct()

    private fun linesOf(content: OrderContent): List<String> = when (content) {
        is Prescription -> content.rps.flatMap(::linesOf)
        is Injection -> content.rps.flatMap(::linesOf)
        is LabTestContent -> content.items.map { "検査：${it.labTest.name}${if (it.item.isUrgent) "（至急）" else ""}" }
        is PhysiologicalContent -> content.items.map { line("検査：${it.procedure.name}", it.item.comment) }
        is ImagingContent -> with(content.detail) {
            val contrast = content.contrastMedicine?.let { "造影：${listOfNotNull(contrastMethod?.name, it.name, contrastQuantity?.let(::plain)?.plus(it.unit)).joinToString(" ")}" }
            listOf(line("照射：$modality", bodyPart, laterality?.name, directions, imageCount?.let { "$it 枚" }, condition, contrast, supplement))
         }
        is RehabilitationContent -> with(content.detail) { listOf(line("リハビリ：$diseaseCategory", content.disease.displayName, "PT".takeIf { hasPt }, "OT".takeIf { hasOt }, "ST".takeIf { hasSt })) }
        is MealContent -> with(content.detail) {
            listOf(line("食事：${startTiming}から", endTiming?.let { "${it}まで" }, content.diet?.name, specialDietKind?.let { "特別食加算（$it）$specialDietDisease" }, content.staple?.name, content.side?.name, content.tube?.name, content.drink?.name, caution))
        }
        is AccountingRequestContent -> content.items.map { line("実施：${it.name}", "数量 ${plain(it.item.quantity)}", it.item.minutes?.let { minutes -> "$minutes 分" }, it.item.note) } +
            content.undecided.map { line("実施：${it.name}（項目は未定）", ProcedureChoices.describe(ProcedureChoices.decode(it.choiceValues)).ifEmpty { null }, "数量 ${plain(it.quantity)}", it.note) }
        is TransfusionContent -> with(content.detail) { listOf(line("輸血：$product", "$units 単位${content.bags?.let { "（$it 袋）" }.orEmpty()}", scheduledTime, emergencyReason?.let { "緊急（$it）" })) }
    }

    private fun linesOf(view: RpView): List<String> {
        val rp = view.rp
        val timings = view.timings.mapNotNull { it.scheduledTime ?: it.timing?.name }.joinToString("・").ifEmpty { null }
        val head = line(
            "Rp ${rp.rpNumber}", view.usageName, rp.usageNote, rp.injectionTechnique, rp.infusionRate, timings, rp.days?.let { "$it 日" }, rp.repeatCount?.let { "$it 回分" },
            rp.intervalDays?.takeIf { it > 0 }?.let { "$it 日おき" }, rp.bodySite, rp.dispensingInstruction?.name, rp.discontinuedFrom?.let { "$it から中止" },
        )
        return listOf(head) + view.items.map { line("Rp ${rp.rpNumber} の${it.name}", plain(it.item.dose) + it.item.unit, it.item.genericSubstitution?.name, it.item.comment) }
    }

    private fun plain(value: BigDecimal): String = value.stripTrailingZeros().toPlainString()
    private fun line(head: String, vararg rest: String?) = (listOf(head) + rest.filterNotNull()).joinToString("　")
}
