package com.sunlightjetrans.kurasecon.medi.karte

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.common.OperationLogTable
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.selectAll
import tools.jackson.databind.JsonNode

/** 病棟の配置図（UC-001 A2） */
class Uc001WardPlansTest : KuraseconTest() {
    private val select = "wardId columns rows version savedBy items { kind roomId label x y width height }"

    private inner class Scene {
        val clinic = clinic().also { at("2026-06-10T09:00") }
        val admin = clinic.admin
        val ward = clinic.ward()
        val first = clinic.room(ward, "301")
        val second = clinic.room(ward, "302")

        fun save(version: Int, vararg items: Map<String, Any?>, by: User = admin, columns: Int = 20, rows: Int = 12) =
            by.mutate("saveWardPlan", "wardId" to ward, "version" to version, "input" to plan(columns, rows, *items), select = select)
        fun refusal(version: Int, vararg items: Map<String, Any?>, by: User = admin, columns: Int = 20, rows: Int = 12) =
            by.refused("saveWardPlan", "wardId" to ward, "version" to version, "input" to plan(columns, rows, *items), select = select)
        fun see(on: String = "2026-06-10", by: User = admin, wardId: Long = ward): JsonNode = by.query("wardPlan", "wardId" to wardId, "on" to on, select = select)
    }

    private fun plan(columns: Int, rows: Int, vararg items: Map<String, Any?>) = mapOf("columns" to columns, "rows" to rows, "items" to items.toList())
    private fun box(x: Int, y: Int, width: Int = 3, height: Int = 2) = mapOf("x" to x, "y" to y, "width" to width, "height" to height)
    private fun room(id: Long, x: Int, y: Int, width: Int = 3, height: Int = 2) = mapOf("kind" to "病室", "roomId" to id) + box(x, y, width, height)
    private fun other(label: String?, x: Int, y: Int, width: Int = 3, height: Int = 2) = mapOf("kind" to "その他", "label" to label) + box(x, y, width, height)
    private fun station(x: Int, y: Int) = mapOf("kind" to "ナースステーション") + box(x, y)
    private val JsonNode.roomIds get() = this["items"].rows.filter { it.text("kind") == "病室" }.map { it["roomId"].asLong() }

    @Test
    fun `UC-001 A2 配置図を保存すると、置いたものがそのままの場所に返り、作っていない病棟は null になる`(): Unit = with(Scene()) {
        assertTrue(see().isNull)
        val saved = save(0, room(first, 0, 0), station(4, 0), station(8, 0), other(" 階段 ", 17, 10))
        assertEquals(listOf(20, 12, 1), listOf("columns", "rows", "version").map { saved[it].asInt() })
        assertEquals(admin.staffId, saved["savedBy"].asLong())
        assertEquals(saved, see())
        val items = saved["items"].rows
        assertEquals(listOf("病室", "ナースステーション", "ナースステーション", "その他"), items.map { it.text("kind") })
        assertEquals(listOf(first, null), listOf(items[0], items[1]).map { it["roomId"].takeIf { id -> !id.isNull }?.asLong() })
        assertEquals("階段", items[3].text("label"))
        assertEquals(listOf(17, 10, 3, 2), listOf("x", "y", "width", "height").map { items[3][it].asInt() })
        assertTrue(see(wardId = clinic.ward("別の架空病棟")).isNull)
    }

    @Test
    fun `BR-541 重なり、はみ出し、名前のない「その他」を、どれを直せばよいかが分かる文で断る`(): Unit = with(Scene()) {
        assertEquals(listOf("301 と 302 が重なっています"), refusal(0, room(first, 0, 0), room(second, 2, 1)).reasons)
        // 辺が接するだけなら、重ならない
        save(0, room(first, 0, 0), room(second, 3, 0), other("階段", 0, 2))
        assertEquals(listOf("デイルームが、方眼からはみ出しています"), refusal(1, other("デイルーム", 18, 0)).reasons)
        assertEquals(listOf("デイルームが、方眼からはみ出しています"), refusal(1, other("デイルーム", 0, -1)).reasons)
        assertEquals(listOf("デイルームが、方眼からはみ出しています"), refusal(1, other("デイルーム", 1, 0, width = Int.MAX_VALUE)).reasons)
        assertEquals(listOf("デイルームの大きさは、横も縦も 1 升以上にしてください"), refusal(1, other("デイルーム", 0, 0, height = 0)).reasons)
        for (label in listOf(null, "  ")) assertEquals(listOf("「その他」には、名前を付けてください"), refusal(1, other(label, 0, 0)).reasons)
        assertEquals(1, refusal(1, other("あ".repeat(21), 0, 0)).reasons.size)
        save(1, other("あ".repeat(20), 0, 0))
        for ((columns, rows) in listOf(3 to 12, 41 to 12, 20 to 3, 20 to 41)) assertEquals("BR-541", refusal(2, columns = columns, rows = rows).rule)
        assertEquals(2, see()["version"].asInt(), "断られた保存は、何も変えない")
    }

    @Test
    fun `BR-542 ほかの病棟の病室と、同じ病室を二度置くことを断り、置いていない病室があっても保存できる`(): Unit = with(Scene()) {
        val elsewhere = clinic.room(clinic.ward("別の架空病棟"), "401")
        assertEquals(listOf("401は、この病棟の病室ではありません"), refusal(0, room(elsewhere, 0, 0)).reasons)
        assertEquals(listOf("301が、二度置かれています"), refusal(0, room(first, 0, 0), room(first, 6, 0)).reasons)
        assertEquals("BR-542", refusal(0, mapOf("kind" to "病室") + box(0, 0)).rule)
        assertEquals("BR-542", refusal(0, other("階段", 0, 0) + ("roomId" to first)).rule)
        assertEquals(listOf(second), save(0, room(second, 0, 0)).roomIds)
    }

    @Test
    fun `BR-277 BR-544 病室や病棟の名前を変えて新しい版になっても、同じ場所に、その日に有効な版で出る`(): Unit = with(Scene()) {
        save(0, room(first, 5, 4))
        val renamed = admin.mutate("changeRoom", "roomId" to first, "effectiveFrom" to "2026-06-15", "input" to mapOf("name" to "3A", "bedCount" to 2), select = "id").recordId
        assertEquals(listOf(listOf(first), listOf(renamed)), listOf("2026-06-14", "2026-06-15").map { see(it).roomIds })
        val newWard = admin.mutate("changeWard", "wardId" to ward, "effectiveFrom" to "2026-06-20", "input" to mapOf("name" to "架空の新病棟", "wardType" to "一般", "isCommunityCare" to false), select = "id").recordId
        val moved = see("2026-06-20", wardId = newWard)
        assertEquals(newWard, moved["wardId"].asLong())
        assertEquals(listOf(5, 4), listOf("x", "y").map { moved["items"][0][it].asInt() })
        assertEquals(moved.roomIds, see("2026-06-20").roomIds, "前の版の病棟の番号でも、同じ配置図が返る")
        at("2026-06-20T09:00")
        // 前の版と新しい版は、同じ病室とみなす
        assertEquals(1, refusal(1, room(first, 0, 0), room(moved.roomIds.single(), 6, 0)).reasons.size)
        assertEquals(moved.roomIds, save(1, room(first, 0, 0)).roomIds)
    }

    @Test
    fun `BR-544 使い終えた病室は返らず、終了日を延ばすと元の場所に戻る。途中で配置図を保存しても、場所は残る`(): Unit = with(Scene()) {
        save(0, room(first, 0, 0), room(second, 5, 0))
        fun end(lastDay: String) = admin.mutate("endRoom", "roomId" to second, "lastDay" to lastDay, select = "id")
        end("2026-06-11")
        assertEquals(listOf(listOf(first, second), listOf(first)), listOf("2026-06-11", "2026-06-12").map { see(it).roomIds })
        at("2026-06-12T09:00")
        assertEquals(listOf(first), save(1, room(first, 0, 4)).roomIds, "画面に出ない病室は、送られてこない")
        end("2026-12-31")
        assertEquals(listOf(5, 0), see("2026-06-12")["items"].rows.single { it["roomId"].asLong() == second }.let { listOf(it["x"].asInt(), it["y"].asInt()) })
        end("2026-06-11")
        save(2, room(first, 0, 4), other("倉庫", 5, 0))
        end("2026-12-31")
        assertEquals(listOf(first), see("2026-06-12").roomIds, "空いた場所に別のものを置いたら、戻らない")
    }

    @Test
    fun `BR-543 二人が同時に直すと、後から保存した人は、だれがいつ保存したかを示して断られる`(): Unit = with(Scene()) {
        val other = clinic.staff(permissions = arrayOf("マスター編集"))
        val name = admin.query("staffMembers", select = "staff { id name }").rows.map { it["staff"] }.single { it.recordId == other.staffId }.text("name")
        save(0, room(first, 0, 0), by = other)
        for (version in listOf(0, 2)) assertEquals(listOf("配置図は、${name}さんが、2026-06-10 09:00 に保存しています。開き直してから、やり直してください"), refusal(version, room(second, 0, 0)).reasons)
        assertEquals("BR-543", admin.refused("deleteWardPlan", "wardId" to ward, "version" to 0).rule)
        assertEquals(listOf(first), see().roomIds)
        save(1, room(second, 0, 0))

        assertEquals(true, other.mutate("deleteWardPlan", "wardId" to ward, "version" to 2).asBoolean())
        assertTrue(see().isNull)
        assertEquals(listOf("配置図は、${name}さんが、2026-06-10 09:00 に自動の並びに戻しています。開き直してから、やり直してください"), refusal(2, room(first, 0, 0)).reasons)
        // 作り直しても、戻す前の画面の番号とは重ならない
        val again = save(0, room(first, 0, 0))["version"].asInt()
        assertTrue(again > 2)
        assertEquals("BR-543", refusal(1, room(second, 0, 0)).rule)
        assertEquals("BR-543", refusal(7, room(second, 0, 0)).rule)
    }

    @Test
    fun `BR-543 マスター編集の権限のない職員は、見ることはできるが、保存も、自動の並びに戻すこともできない`(): Unit = with(Scene()) {
        val nurse = clinic.staff(occupation = "看護師")
        save(0, room(first, 0, 0))
        assertEquals("FORBIDDEN", refusal(1, room(second, 0, 0), by = nurse).code)
        assertEquals("FORBIDDEN", nurse.refused("deleteWardPlan", "wardId" to ward, "version" to 1).code)
        assertEquals(listOf(first), see(by = nurse).roomIds)
        admin.mutate("deleteWardPlan", "wardId" to ward, "version" to 1)
        val logs = institutionTransaction(clinic.id) {
            OperationLogTable.selectAll().where { OperationLogTable.operation inList listOf("saveWardPlan", "deleteWardPlan") }.map { Triple(it[OperationLogTable.operation], it[OperationLogTable.staffId], it[OperationLogTable.isSucceeded]) }.toSet()
        }
        assertEquals(setOf(Triple("saveWardPlan", admin.staffId, true), Triple("saveWardPlan", nurse.staffId, false), Triple("deleteWardPlan", nurse.staffId, false), Triple("deleteWardPlan", admin.staffId, true)), logs, "どちらの操作も、操作ログに残る（NFR-019）")
    }

    @Test
    fun `UC-001 A2 ほかの医療機関の病棟の配置図は、見えず、変えられない`(): Unit = with(Scene()) {
        save(0, room(first, 0, 0))
        val stranger = clinic("別の架空病院").admin
        assertEquals("NOT_FOUND", stranger.refusedQuery("wardPlan", "wardId" to ward, "on" to "2026-06-10", select = select).code)
        assertEquals("NOT_FOUND", refusal(1, by = stranger).code)
        assertEquals("NOT_FOUND", stranger.refused("deleteWardPlan", "wardId" to ward, "version" to 1).code)
    }
}
