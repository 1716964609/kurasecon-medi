package com.sunlightjetrans.kurasecon.medi.demo

import java.time.LocalDate

/** 病棟の配置図（UC-001 A2）。どちらも架空の建物で、実在の病院の図面は写していない。ほかの病棟には入れず、自動の並びを見せる */
object DemoWardPlans {
    private class Place(val label: String, val x: Int, val y: Int, val width: Int, val height: Int, val kind: String = "その他")

    private fun room(name: String, x: Int, y: Int, width: Int, height: Int) = Place(name, x, y, width, height, "病室")
    private fun station(x: Int, y: Int, width: Int, height: Int) = Place("ナースステーション", x, y, width, height, "ナースステーション")

    /** L 字の建物。縦の廊下（4、5 列目）と横の廊下（9、10 行目）が交わる角に、ナースステーションを置く */
    private val cornered = listOf(
        station(6, 5, 4, 4),
        // 一人部屋は、ナースステーションのすぐ前
        room("302", 1, 6, 3, 2), room("301", 6, 11, 4, 3), room("303", 11, 11, 4, 3),
        Place("階段", 4, 0, 2, 1), Place("エレベーター", 1, 9, 3, 2), Place("デイルーム", 17, 5, 4, 4),
    )

    /** ナースステーションのまわりを、廊下が一周する建物 */
    private val ringed = listOf(
        station(6, 5, 6, 2),
        room("401", 4, 0, 5, 3), room("402", 9, 0, 5, 3), room("403", 14, 3, 4, 6), room("404", 4, 9, 5, 3),
        Place("リハビリ室", 9, 9, 5, 3), Place("エレベーター", 1, 5, 3, 2),
    )

    fun fill(admin: DemoApi, on: LocalDate) {
        val wards = admin.query("availableWards", "on" to on, select = "ward { id name } rooms { id name }")
        fun save(name: String, columns: Int, rows: Int, places: List<Place>) {
            val ward = wards.single { it["ward"]["name"].asString() == name }
            val rooms = ward["rooms"].associate { it["name"].asString() to it.recordId }
            val items = places.filter { it.kind != "病室" || it.label in rooms }.map {
                val what = if (it.kind == "病室") "roomId" to rooms.getValue(it.label) else "label" to it.label
                mapOf("kind" to it.kind, what, "x" to it.x, "y" to it.y, "width" to it.width, "height" to it.height)
            }
            admin.mutate("saveWardPlan", "wardId" to ward["ward"].recordId, "version" to 0, "input" to mapOf("columns" to columns, "rows" to rows, "items" to items), select = "version")
        }
        save("3 階一般病棟", 22, 14, cornered)
        save("4 階地域包括ケア病棟", 18, 12, ringed)
    }
}
