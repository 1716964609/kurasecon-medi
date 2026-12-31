package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.Masters.procedure
import com.sunlightjetrans.kurasecon.medi.Masters.steps
import com.sunlightjetrans.kurasecon.medi.User

/**
 * 照射と輸血の行為、リハビリの加算とコメントと、オーダーとの対応。コードはすべて架空のもの。
 * 点数は、2026-06-01 から適用される医科点数表の値（docs/score-references.md の第 4 節から第 6 節）
 */
object OrderCostMasters {
    /** 呼吸器の対応は、わざと登録しない */
    private val REHABILITATIONS = listOf(1 to "脳血管", 2 to "運動器", 3 to "廃用症候群", 4 to "心大血管")
    private val SECTIONS = mapOf("脳血管" to "H001", "運動器" to "H002", "廃用症候群" to "H001-2", "心大血管" to "H000")
    private val ADDITIONS = listOf("初期", "急性期", "休日")
    private val REASONS = listOf("発症日", "手術日", "急性増悪日", "治療開始日")
    private val STATES = listOf("ア", "イ", "ウ", "エ")
    const val REHABILITATION_STANDARD = "架空のリハ加算の届出"
    const val SPINE = "頭部・胸部・腹部・脊椎"

    val procedures: List<Map<String, Any?>> = listOf(
        procedure("701", "写真診断（単純・頭部など）", 85, "700", more = steps(1, 5, 1, "42.5")), procedure("702", "写真診断（単純・その他）", 43, "700", more = steps(1, 5, 1, "21.5")),
        procedure("703", "写真診断（特殊）", 96, "700"), procedure("704", "写真診断（造影剤使用）", 72, "700", more = steps(1, 5, 1, "36")),
        procedure("711", "撮影（単純・デジタル）", 68, "700", more = steps(1, 5, 1, "34")), procedure("712", "撮影（特殊・デジタル）", 270, "700"), procedure("713", "撮影（造影剤使用・デジタル）", 154, "700", more = steps(1, 5, 1, "77")),
        procedure("721", "電子画像管理加算（単純）", 57, "700"), procedure("722", "電子画像管理加算（特殊）", 58, "700"), procedure("723", "電子画像管理加算（造影剤使用）", 66, "700"),
        procedure("731", "造影剤注入手技（注腸）", 360, "700"), procedure("732", "透視診断", 110, "700"),
        procedure("741", "CT 撮影（16 列以上 64 列未満）", 900, "700"), procedure("742", "CT 撮影（イからニまで以外）", 560, "700"), procedure("743", "MRI 撮影（1.5 テスラ以上 3 テスラ未満）", 1330, "700"),
        procedure("751", "コンピューター断層診断", 450, "700"), procedure("752", "造影剤使用加算（CT）", 500, "700"), procedure("753", "電子画像管理加算（CT・MRI）", 120, "700"),
        procedure("501", "保存血液輸血（1 回目）", 450, "500"), procedure("502", "保存血液輸血（2 回目以降）", 350, "500"), procedure("503", "輸血の乳幼児加算", 55, "500"), procedure("504", "輸血管理料Ⅱ", 121, "500"),
        procedure("801", "脳血管疾患等リハビリテーション料（Ⅰ）", 245, "800") + ("sectionCode" to "H001"), procedure("802", "運動器リハビリテーション料（Ⅰ）", 185, "800") + ("sectionCode" to "H002"),
        procedure("803", "廃用症候群リハビリテーション料（Ⅰ）", 180, "800") + ("sectionCode" to "H001-2"), procedure("804", "心大血管疾患リハビリテーション料（Ⅰ）", 205, "800") + ("sectionCode" to "H000"),
        procedure("809", "架空の疾患別ではない訓練", 100, "800") + ("sectionCode" to "H999"),
    ) + REHABILITATIONS.flatMap { (n, category) ->
        listOf(
            procedure("8${n}1", "早期加算（$category・1～3 日）", 60, "800"), procedure("8${n}2", "早期加算（$category・4～14 日）", 25, "800"), procedure("8${n}3", "初期加算（$category）", 45, "800"),
            procedure("8${n}4", "急性期加算（$category）", 50, "800"), procedure("8${n}5", "休日加算（$category）", 25, "800"),
        )
    }

    /** 選択式コメント。実際の一覧と同じように、年月日の記入が要る */
    val comments: List<Map<String, Any?>> get() = REHABILITATIONS.flatMap { (n, category) ->
        ADDITIONS.flatMapIndexed { i, addition -> REASONS.mapIndexed { j, reason -> comment("9$n$i$j", "$reason（$addition・$category）") } } + STATES.mapIndexed { i, state -> comment("9${n}9$i", "要件$state（$category）") }
    }
    private fun comment(code: String, text: String) = mapOf("code" to code, "text" to text, "needsValue" to true)

    /** 対応を、「準備中」の版に登録する */
    fun register(clerk: User, revision: Long) {
        fun rule(kind: String, code: String, role: String, basis: String, vararg conditions: String) = clerk.mutate(
            "registerOrderCostRule",
            "input" to mapOf("scoreTableRevisionId" to revision, "orderKind" to kind, "requirement" to conditions.joinToString("\n"), "procedureCode" to code, "role" to role, "quantityBasis" to basis, "source" to "docs/score-references.md"),
            select = "id",
        )
        fun imaging(code: String, role: String, basis: String, vararg conditions: String) = rule("照射", code, role, basis, *conditions)
        imaging("701", "写真診断", "枚数", "撮影の方法=単純撮影", "部位の区分=$SPINE")
        imaging("702", "写真診断", "枚数", "撮影の方法=単純撮影", "部位の区分=その他")
        imaging("703", "写真診断", "1回", "撮影の方法=特殊撮影")
        imaging("704", "写真診断", "枚数", "撮影の方法=造影剤使用撮影")
        imaging("711", "撮影", "枚数", "撮影の方法=単純撮影", "デジタル=はい")
        imaging("712", "撮影", "1回", "撮影の方法=特殊撮影", "デジタル=はい")
        imaging("713", "撮影", "枚数", "撮影の方法=造影剤使用撮影", "デジタル=はい")
        imaging("721", "電子画像管理加算", "1回", "撮影の方法=単純撮影", "デジタル=はい")
        imaging("722", "電子画像管理加算", "1回", "撮影の方法=特殊撮影", "デジタル=はい")
        imaging("723", "電子画像管理加算", "1回", "撮影の方法=造影剤使用撮影", "デジタル=はい")
        imaging("731", "造影剤注入手技", "1回", "造影の方法=注腸")
        imaging("732", "透視診断", "1回", "撮影の方法=透視")
        imaging("741", "撮影", "1回", "装置の性能=16 列以上 64 列未満")
        imaging("742", "撮影", "1回", "装置の性能=イからニまで以外")
        imaging("743", "撮影", "1回", "装置の性能=1.5 テスラ以上 3 テスラ未満")
        imaging("751", "コンピューター断層診断", "1回", "撮影の方法=CT|MRI")
        imaging("752", "造影剤使用加算", "1回", "撮影の方法=CT", "造影=あり")
        imaging("753", "電子画像管理加算", "1回", "撮影の方法=CT|MRI")
        rule("輸血", "501", "輸血料", "輸血量の最初の200mL", "製剤の種類=赤血球・全血|血小板")
        rule("輸血", "502", "輸血料", "輸血量の残り", "製剤の種類=赤血球・全血|血小板")
        for ((n, category) in REHABILITATIONS) {
            fun add(code: String, addition: String, vararg more: String) = rule("リハビリ", code, "リハビリの加算", "単位数", "疾患別の区分=$category", "区分番号=${SECTIONS[category]}", "加算=$addition", *more)
            add("8${n}1", "早期（1～3 日）")
            add("8${n}2", "早期（4～14 日）")
            add("8${n}3", "初期", "施設基準=$REHABILITATION_STANDARD")
            add("8${n}4", "急性期", "施設基準=$REHABILITATION_STANDARD")
            add("8${n}5", "休日")
            fun note(code: String, role: String, vararg conditions: String) = clerk.mutate(
                "registerOrderCostRule",
                "input" to mapOf("scoreTableRevisionId" to revision, "orderKind" to "リハビリ", "requirement" to (listOf("疾患別の区分=$category") + conditions).joinToString("\n"), "commentCode" to code, "role" to role, "quantityBasis" to "1回", "source" to "docs/score-references.md"),
                select = "id",
            )
            ADDITIONS.forEachIndexed { i, addition -> REASONS.forEachIndexed { j, reason -> note("9$n$i$j", "起算日のコメント", "加算=$addition", "加算の起算日の種別=$reason") } }
            STATES.forEachIndexed { i, state -> note("9${n}9$i", "状態のコメント", "加算=急性期", "急性期の状態=$state") }
        }
    }
}
