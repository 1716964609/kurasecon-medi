package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.JobHandler
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList

/** レセプトの保留と、月遅れの請求（UC-070） */
object ReceiptHolds {
    val HELD = setOf(ReceiptStatus.請求保留, ReceiptStatus.システム保留)

    /** 会計からの作り直しと重ならないように、診療月ごとに順番に行う */
    private fun lock(id: Long): Receipt {
        serialize("receipts:${ReceiptTable.get(id).treatmentMonth}")
        return ReceiptTable.lock(id)
    }

    fun hold(id: Long): Receipt {
        val receipt = lock(id)
        if (receipt.status in HELD) reject("このレセプトは、すでに保留しています")
        if (Receipts.submittedOf(listOf(receipt)).isNotEmpty()) reject("請求したレセプトは、保留にできません")
        // 作成済みのファイルに入っていれば、そのファイルは提出できなくなる
        return ReceiptTable.save(receipt.copy(status = ReceiptStatus.請求保留, ukeFileId = null))
    }

    fun release(id: Long, claimMonth: YearMonth, isInsuranceConfirmed: Boolean): Receipt {
        val receipt = lock(id)
        if (receipt.status !in HELD) reject("このレセプトは、保留していません")
        if (receipt.status == ReceiptStatus.システム保留 && !isInsuranceConfirmed) reject("保留中に保険が変わりました。保険を確認してから、保留を解除してください", "BR-206")
        if (claimMonth <= YearMonth.parse(receipt.treatmentMonth)) reject("請求年月は、診療月の翌月以降にしてください")
        if (AppClock.today() > ClaimFiles.deadlineOf(claimMonth)) reject("${claimMonth.year} 年 ${claimMonth.monthValue} 月の請求は締め切りました。後の月を選んでください", "BR-202")
        return ReceiptTable.save(receipt.copy(status = ReceiptStatus.保留解除, claimMonth = claimMonth.toString()))
    }

    /** BR-206：保留中に、患者の保険が変わった */
    fun suspend(patientId: Long) {
        fun held() = ReceiptTable.list { (ReceiptTable.patientId eq patientId) and (ReceiptTable.status eq ReceiptStatus.請求保留) }
        held().map { it.treatmentMonth }.distinct().sorted().forEach { serialize("receipts:$it") }
        held().forEach { ReceiptTable.overwrite(it.copy(status = ReceiptStatus.システム保留)) }
    }
}

val suspendHeldReceipts = JobHandler { patientId -> ReceiptHolds.suspend(patientId) }

class ReceiptHoldQuery : Query {
    @GraphQLDescription("UC-070：保留中のレセプト。診療月にかかわらず、古い順にすべて返す")
    fun heldReceipts(): List<ReceiptView> =
        Receipts.view(ReceiptTable.list { ReceiptTable.status inList ReceiptHolds.HELD }).sortedWith(compareBy({ it.receipt.treatmentMonth }, { it.patient.patientNumber }, { it.receipt.id }))
}

class ReceiptHoldMutation : Mutation {
    @GraphQLDescription("UC-070 手順 1・2：レセプトを 1 件保留にし、請求ファイルから外す")
    fun holdReceipt(id: Long): ReceiptView = Receipts.view(listOf(ReceiptHolds.hold(id))).single()

    @GraphQLDescription("UC-070 手順 3・4：保留を解除し、請求する年月を選ぶ。「システム保留」では、保険を確認したことを insuranceConfirmed で示す（BR-206）")
    fun releaseReceipt(id: Long, claimMonth: String, insuranceConfirmed: Boolean = false): ReceiptView =
        Receipts.view(listOf(ReceiptHolds.release(id, parseYearMonth(claimMonth), insuranceConfirmed))).single()
}
