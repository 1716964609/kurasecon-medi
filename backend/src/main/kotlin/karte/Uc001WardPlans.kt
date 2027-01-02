package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.validate
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.deleteWhere

@GraphQLDescription("病棟の配置図。左上の升目を 0, 0 とする")
data class WardPlan(
    val wardId: Long,
    @GraphQLDescription("横の升目の数") val columns: Int,
    @GraphQLDescription("縦の升目の数") val rows: Int,
    val items: List<WardPlanItem>,
    @GraphQLDescription("保存するときに渡す、版の番号") val version: Int,
    val savedAt: OffsetDateTime,
    val savedBy: Long,
)

@GraphQLDescription("配置図に置いたもの")
data class WardPlanItem(
    val kind: WardPlanItemKind,
    @GraphQLDescription("病室のとき。on の日に有効な版の id") val roomId: Long?,
    @GraphQLDescription("「その他」のとき。ナースステーションでは付けても付けなくてもよい") val label: String?,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

data class WardPlanInput(
    @GraphQLDescription("横の升目の数。4～40") val columns: Int,
    @GraphQLDescription("縦の升目の数。4～40") val rows: Int,
    val items: List<WardPlanItemInput>,
)

data class WardPlanItemInput(
    val kind: WardPlanItemKind,
    @GraphQLDescription("病室のときに付ける。どの版の id でもよい") val roomId: Long? = null,
    @GraphQLDescription("「その他」では必要。20 文字まで") val label: String? = null,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

/** 病棟の配置図（UC-001 A2）。病室は最初の版の番号で覚え、返すときに、その日に有効な版に直す */
private object WardPlans {
    fun find(ward: Ward): WardPlanRecord? = WardPlanTable.list { WardPlanTable.wardId eq ward.placeId }.singleOrNull()

    fun itemsOf(plan: WardPlanRecord) = WardPlanItemTable.list { WardPlanItemTable.wardPlanId eq plan.id }

    fun view(wardId: Long, plan: WardPlanRecord, on: LocalDate): WardPlan {
        val items = itemsOf(plan)
        val rooms = roomsOn(items.mapNotNull { it.roomId }, on)
        val shown = items.filter { it.roomId == null || it.roomId in rooms }
        return WardPlan(wardId, plan.columns, plan.rows, shown.map { WardPlanItem(it.kind, it.roomId?.let(rooms::getValue), it.label, it.x, it.y, it.width, it.height) }, plan.version, plan.savedAt, plan.savedBy)
    }

    /** 最初の版の番号ごとの、その日に有効な版の番号 */
    fun roomsOn(placeIds: List<Long>, on: LocalDate): Map<Long, Long> =
        if (placeIds.isEmpty()) emptyMap()
        else RoomTable.list { (RoomTable.id inList placeIds) or (RoomTable.firstVersionId inList placeIds) }.filter { on in it.period }.associate { it.placeId to it.id }
}

class WardPlanQuery : Query {
    @GraphQLDescription("UC-001 A2：病棟の配置図を見る。作っていなければ null")
    fun wardPlan(wardId: Long, on: LocalDate): WardPlan? = WardPlans.find(WardTable.get(wardId))?.takeIf { it.isUsed }?.let { WardPlans.view(wardId, it, on) }
}

class WardPlanMutation : Mutation {
    @GraphQLDescription("UC-001 A2：病棟の配置図を保存する。全体を一度に置きかえる。初めて作るときの version は 0")
    fun saveWardPlan(wardId: Long, version: Int, input: WardPlanInput): WardPlan {
        requirePermission(MASTER_EDIT)
        val ward = lockPlace(wardId)
        val old = WardPlans.find(ward)
        requireLatest(old, version)
        val items = placed(ward, input)
        val hidden = old?.takeIf { it.isUsed }?.let { hiddenIn(it, input, items) }.orEmpty()
        val plan = record(ward, old, input.columns, input.rows, isUsed = true)
        WardPlanItemTable.deleteWhere { wardPlanId eq plan.id }
        WardPlanItemTable.addAll((items + hidden).map { it.copy(id = 0, wardPlanId = plan.id) })
        return WardPlans.view(wardId, plan, AppClock.today())
    }

    @GraphQLDescription("UC-001 A2：配置図をやめて、自動の並びに戻す")
    fun deleteWardPlan(wardId: Long, version: Int): Boolean {
        requirePermission(MASTER_EDIT)
        val ward = lockPlace(wardId)
        val old = WardPlans.find(ward)
        requireLatest(old, version)
        if (old == null || !old.isUsed) reject("この病棟には、配置図がありません")
        record(ward, old, old.columns, old.rows, isUsed = false)
        WardPlanItemTable.deleteWhere { wardPlanId eq old.id }
        return true
    }

    /** 同時に保存する人を、病棟の最初の版で待たせる。まだ配置図の行がないときにも効く */
    private fun lockPlace(wardId: Long): Ward = WardTable.lock(WardTable.get(wardId).placeId)

    /** 後から保存した人を断る（BR-543） */
    private fun requireLatest(old: WardPlanRecord?, version: Int) {
        val current = old?.takeIf { it.isUsed }?.version ?: 0
        if (version == current) return
        if (old == null) reject("この病棟には、配置図がまだありません。開き直してから、やり直してください", "BR-543")
        val who = "${StaffTable.get(old.savedBy).name}さんが、${old.savedAt.atZoneSameInstant(JST).format(MINUTES)} に"
        reject("配置図は、$who${if (old.isUsed) "保存しています" else "自動の並びに戻しています"}。開き直してから、やり直してください", "BR-543")
    }

    private fun record(ward: Ward, old: WardPlanRecord?, columns: Int, rows: Int, isUsed: Boolean): WardPlanRecord {
        val plan = WardPlanRecord(old?.id ?: 0, institutionId(), ward.placeId, columns, rows, isUsed, (old?.version ?: 0) + 1, AppClock.now(), actor().staffId)
        return if (old == null) WardPlanTable.add(plan) else WardPlanTable.save(plan)
    }

    /** 置けるかを調べ、病室を最初の版の番号に直す（BR-541、BR-542） */
    private fun placed(ward: Ward, input: WardPlanInput): List<WardPlanItemRecord> {
        if (input.columns !in SIZE || input.rows !in SIZE) reject("方眼の大きさは、横も縦も ${SIZE.first}～${SIZE.last} にしてください", "BR-541")
        // どれも 1 升以上を使うので、升目の数より多ければ、必ず重なる
        if (input.items.size > input.columns * input.rows) reject("置いたものが、升目の数より多くなっています", "BR-541")
        val rooms = RoomTable.getAll(input.items.mapNotNull { it.roomId }).associateBy { it.id }
        val wards = WardTable.listByIds(rooms.values.map { it.wardId })
        val names = input.items.map { item -> item.roomId?.takeIf { item.kind == WardPlanItemKind.病室 }?.let { rooms.getValue(it).name } ?: item.label?.trim()?.ifEmpty { null } ?: item.kind.name }
        validate {
            for ((item, name) in input.items.zip(names)) {
                if (item.kind == WardPlanItemKind.病室) check(item.roomId != null, "BR-542") { "置く病室を選んでください" }
                else check(item.roomId == null, "BR-542") { "「$name」には、病室を付けられません" }
                if (item.kind == WardPlanItemKind.その他) check(!item.label.isNullOrBlank(), "BR-541") { "「その他」には、名前を付けてください" }
                check(item.label.orEmpty().trim().length <= LABEL_LENGTH, "BR-541") { "「$name」の名前は、$LABEL_LENGTH 文字までにしてください" }
                if (item.width < 1 || item.height < 1) add("${name}の大きさは、横も縦も 1 升以上にしてください", "BR-541")
                else check(item.isInside(input), "BR-541") { "${name}が、方眼からはみ出しています" }
            }
            val placedRooms = input.items.filter { it.kind == WardPlanItemKind.病室 }.mapNotNull { it.roomId?.let(rooms::getValue) }
            for (room in placedRooms.distinct()) check(wards.getValue(room.wardId).placeId == ward.placeId, "BR-542") { "${room.name}は、この病棟の病室ではありません" }
            for (same in placedRooms.groupBy { it.placeId }.values) check(same.size == 1, "BR-542") { "${same.first().name}が、二度置かれています" }
            overlaps(input.items).take(SHOWN).forEach { (a, b) -> add("${names[a]} と ${names[b]} が重なっています", "BR-541") }
        }
        return input.items.map { item ->
            val isRoom = item.kind == WardPlanItemKind.病室
            WardPlanItemRecord(0, 0, item.kind, item.roomId?.let { rooms.getValue(it).placeId }, item.label?.trim()?.takeIf { it.isNotEmpty() && !isRoom }, item.x, item.y, item.width, item.height)
        }
    }

    /**
     * 使い終えて画面に出ない病室の場所も、残しておく（BR-544）。画面は、出ていない病室を送れないため。
     * 新しく置いたものと重なるか、方眼に入らなくなったら、残さない
     */
    private fun hiddenIn(old: WardPlanRecord, input: WardPlanInput, items: List<WardPlanItemRecord>): List<WardPlanItemRecord> {
        val before = WardPlans.itemsOf(old).filter { it.roomId != null }
        val usable = WardPlans.roomsOn(before.mapNotNull { it.roomId }, AppClock.today())
        val sent = items.mapNotNull { it.roomId }.toSet()
        return before.filter { item ->
            item.roomId !in usable && item.roomId !in sent && item.x + item.width <= input.columns && item.y + item.height <= input.rows && items.none { it.box.overlaps(item.box) }
        }
    }

    private fun overlaps(items: List<WardPlanItemInput>): Sequence<Pair<Int, Int>> = sequence {
        val boxes = items.map { Box(it.x, it.y, it.width, it.height) }
        for (a in boxes.indices) for (b in a + 1..boxes.lastIndex) if (boxes[a].overlaps(boxes[b])) yield(a to b)
    }

    private fun WardPlanItemInput.isInside(plan: WardPlanInput) = x >= 0 && y >= 0 && x.toLong() + width <= plan.columns && y.toLong() + height <= plan.rows
    private val WardPlanItemRecord.box get() = Box(x, y, width, height)

    private data class Box(val x: Int, val y: Int, val width: Int, val height: Int) {
        fun overlaps(other: Box) = x < other.x.toLong() + other.width && other.x < x.toLong() + width && y < other.y.toLong() + other.height && other.y < y.toLong() + height
    }

    private companion object {
        val SIZE = 4..40
        const val LABEL_LENGTH = 20

        /** 一度に示す、重なりの数 */
        const val SHOWN = 20
        val MINUTES: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    }
}
