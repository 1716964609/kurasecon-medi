package com.sunlightjetrans.kurasecon.medi.demo

import java.time.LocalDate

/**
 * 国のマスターの代わりに入れる、見本の点数表、薬、病名、ルール。外来でよく使う項目は、告示と通知から作った DemoScore のもの。
 * 名前に「架空の」が付くものは、コード、点数、薬価も、本物ではない
 */
object DemoMasters {
    /** 適用日。2 か月前の外来も作るので、この日の 2 か月後からなら、いつ入れても使える */
    const val FROM = "2026-06-01"
    private const val SOURCE = "架空の点数表"
    const val NAME = "見本の点数表（令和8年6月）"

    val CARDIOGRAM = DemoScore.code("D208/1")
    val TREATMENT = DemoScore.code("J000/1")
    val EXERCISE_THERAPY = DemoScore.code("H002/1イ")

    /** DPC を試す病名（大腿骨頚部骨折 閉鎖性）と分類（股関節・大腿近位の骨折、手術なし、ほかの病院からの転院ではない） */
    const val DPC_DISEASE = "S7200"
    const val DPC_CLASSIFICATION = "160800xx99xxx0"

    /** 算定ナビを試す病名と検査（UC-090 の確認の例） */
    const val HYPERTENSION = "201"
    const val TUMOR = "207"
    const val HEART_FAILURE = "209"

    /** 癌胎児性抗原、BNP、NT-proBNP、悪性腫瘍特異物質治療管理料 */
    val TUMOR_MARKER = DemoScore.code("D009/3")
    val MONTHLY_TEST = DemoScore.code("D008/19/脳性Na利尿ペプチド（BNP）")
    val HEART_TEST = DemoScore.code("D008/21")
    private val TUMOR_CARE = DemoScore.code("B001/3ロ（1）")

    /** 施設基準の略称。病棟ごとに届け出るものと、病院全体のもの */
    const val WARD_STANDARD = "一般入院"
    const val HOSPITAL_STANDARD = "架空連携"

    private val PROCEDURES = DemoScore.procedures

    val MEDICINES = listOf(
        Medicine("101", "架空の降圧錠", "錠", "10.40", "内用"), Medicine("102", "架空の解熱鎮痛錠", "錠", "6.10", "内用"), Medicine("103", "架空の胃薬カプセル", "カプセル", "12.30", "内用"),
        Medicine("104", "架空の保湿軟膏", "g", "8.20", "外用"), Medicine("105", "架空の補液", "mL", "0.50", "注射"), Medicine("106", "架空の赤血球製剤", "袋", "9000.00", "注射"),
    )

    /** 見せるための患者（DemoShowcase）だけで使う薬 */
    val SHOWCASE_MEDICINES = listOf(
        Medicine("121", "架空の抗菌薬（点滴）", "瓶", "450.00", "注射"), Medicine("122", "架空の抗菌薬錠", "錠", "38.50", "内用"), Medicine("123", "架空の血糖降下錠", "錠", "10.40", "内用"),
        Medicine("124", "架空の脂質を下げる錠", "錠", "14.20", "内用"), Medicine("125", "架空の吸入薬", "本", "1850.00", "外用"), Medicine("126", "架空の気道を広げる貼り薬", "枚", "27.60", "外用"),
        Medicine("127", "架空の抗ウイルス錠", "錠", "96.30", "内用"), Medicine("128", "架空の神経の痛みの錠", "錠", "31.70", "内用"), Medicine("129", "架空の骨を強くする錠", "錠", "19.80", "内用"),
        Medicine("130", "架空の血栓を防ぐ錠", "錠", "10.10", "内用"), Medicine("131", "架空のかゆみ止め軟膏", "g", "12.90", "外用"),
    )

    data class Medicine(val code: String, val name: String, val unit: String, val price: String, val form: String)

    private val DISEASES = listOf(HYPERTENSION to "架空の高血圧症", "202" to "架空の肺炎", "203" to "架空の大腿骨骨折", "204" to "架空のかぜ", "205" to "架空の打撲と捻挫", "206" to "架空の股関節の病気", TUMOR to "架空の悪性腫瘍", "208" to "架空の貧血", HEART_FAILURE to "架空の心不全")

    /** 見せるための患者の病名。名前は本物で、コードは見本のもの。ICD10 は決めていない */
    private val SHOWCASE_DISEASES = listOf("肺炎", "2型糖尿病", "高血圧症", "大腿骨頸部骨折", "骨粗鬆症", "脂質異常症", "感染性粉瘤", "気管支喘息", "アトピー性皮膚炎", "帯状疱疹").mapIndexed { i, name -> "${211 + i}" to name }

    /** 特掲診療料の施設基準等の別表第一にある病気（悪性新生物、喘息）に当たるもの */
    private val SPECIFIC_DISEASES = setOf("架空の悪性腫瘍", "気管支喘息")

    fun diseaseCode(name: String): String = SHOWCASE_DISEASES.single { it.second == name }.first

    /** 選択式コメント。最後の 1 件は、値（日付）の記入が要る */
    private val COMMENTS = listOf("901" to "架空の理由（症状が強いため）", "902" to "架空の理由（経過をみるため）", "903" to "架空の実施日")

    private const val FEE_SOURCE = "docs/kurasecon-medi-jibaiseki-v1.0.md の UC-078 の表"

    private fun accidentFee(code: String, name: String, value: Int, column: String?, category: String, vararg more: Pair<String, Any?>) = mapOf<String, Any?>(
        "code" to code, "name" to name, "appliesTo" to "両方", "valueType" to "金額", "value" to "$value", "statementColumn" to column, "usesTechnicalRate" to true, "categoryCode" to category, "basis" to FEE_SOURCE, "validFrom" to FROM,
    ) + more

    /** 労災と自賠責だけの項目。金額は UC-078 の表の値で、表にないものは入れない。見本なので、適用日は点数表に合わせる */
    private val ACCIDENT_FEES = listOf(
        accidentFee("J01", "初診料（労災・自賠責）", 3850, "診察", "11", "replacesSectionCode" to "A000"),
        accidentFee("J02", "再診料（労災・自賠責）", 1430, "診察", "12", "replacesSectionCode" to "A001"),
        accidentFee("J03", "再診時療養指導管理料", 920, "診察", "13"),
        accidentFee("J04", "救急医療管理加算（入院外）", 1250, "診察", "11"),
        accidentFee("J05", "救急医療管理加算（入院）", 6900, "診察", "90", "maxDays" to 7),
        accidentFee("J06", "入院室料加算（個室）", 11000, "その他", "90", "isUpperLimit" to true),
        accidentFee("J07", "入院室料加算（2 人部屋、3 人部屋）", 5500, "その他", "90", "isUpperLimit" to true),
        accidentFee("J08", "入院室料加算（4 人部屋）", 4400, "その他", "90", "isUpperLimit" to true),
        accidentFee("J09", "食事（Ⅰ）（労災・自賠責）", 880, "食事", "97", "replacesSectionCode" to "食事（Ⅰ）"),
        accidentFee("J10", "食事（Ⅱ）（労災・自賠責）", 720, "食事", "97", "replacesSectionCode" to "食事（Ⅱ）"),
        accidentFee("J11", "特別食加算（労災・自賠責）", 90, "食事", "97", "replacesSectionCode" to "特別食"),
        accidentFee("J12", "食堂加算（労災・自賠責）", 60, "食事", "97", "replacesSectionCode" to "食堂"),
        accidentFee("J13", "外来管理加算の特例", 52, "技術", "12", "valueType" to "点数"),
        accidentFee("J14", "療養の給付請求書取扱料", 2200, null, "80", "appliesTo" to "労災", "usesTechnicalRate" to false),
        accidentFee("J15", "初回入院時諸費用", 2000, "その他", "90", "appliesTo" to "自賠責", "usesTechnicalRate" to false, "isUpperLimit" to true, "maxTimes" to 1),
    )

    /** 算定ナビの手がかりが出るルールと、必要な記載。確定する前に登録する（UC-093） */
    private fun registerHintRules(admin: DemoApi, revision: Long, lifestyleCare: Long, referral: Long) {
        fun rule(code: String, type: String, source: String, vararg more: Pair<String, Any?>) =
            admin.mutate("registerCalculationRule", "input" to mapOf("scoreTableRevisionId" to revision, "procedureCode" to code, "ruleType" to type, "source" to source, *more), select = "id").recordId
        fun require(rule: Long, role: String, name: String, vararg keywords: String, source: String = SOURCE) = admin.mutate(
            "saveRecordRequirement",
            "input" to mapOf("calculationRuleId" to rule, "role" to role, "name" to name, "keywords" to keywords.joinToString("\n"), "recordKind" to "診療録", "responsibleRole" to "医師", "source" to source), select = "id",
        )
        val tumorCare = rule(TUMOR_CARE, "加算", "告示 Ｂ００１ ３ ロ、注２", "requirement" to "実施=$TUMOR_MARKER\n病名=架空の悪性腫瘍", "needsRecord" to true)
        require(tumorCare, "必要な記載", "検査の結果と治療計画の要点", "治療計画", "治療方針", source = "通知 Ｂ００１ ３ (３)")
        rule(MONTHLY_TEST, "算定回数", "通知 Ｄ００８ (７) ア", "unit" to "月", "maxCount" to 1)
        require(lifestyleCare, "行ったことを示す語句", "療養計画書", "療養計画書")
        require(referral, "行ったことを示す語句", "診療情報提供書", "診療情報提供書を作成", "診療情報提供書を渡", "紹介状を書", "紹介状を作成", "紹介状を渡")
        rule(HEART_TEST, "病名", "通知 Ｄ００８ (10) ア", "requirement" to "病名=架空の心不全")
    }

    /** 「準備中」の版の初診料。前の版との差と、照合の答えが見えるように、点数を変えてある */
    const val NEXT_FIRST_VISIT = 310
    const val NEXT_NAME = "架空の点数表（次の版）"
    val FIRST_VISIT = DemoScore.code("A000")

    /**
     * 算定ルール、必要な記載、照合と確定を試すための、「準備中」の版（UC-005、UC-009、UC-093）。[from] は先の日にする。
     * 渡さない種類のマスターは、前の版のまま続く。
     */
    fun registerNext(admin: DemoApi, from: LocalDate) {
        val current = admin.query("scoreTableRevisions", select = "id").single().recordId
        val procedures = PROCEDURES.map { if (it["code"] == FIRST_VISIT) it + ("points" to "$NEXT_FIRST_VISIT") else it }
        val next = admin.mutateLarge("importNationalMasters", "files" to mapOf("name" to NEXT_NAME, "effectiveFrom" to "$from", "procedures" to procedures), "NationalMasterFilesInput", select = "id").recordId
        admin.mutate("copyCalculationRules", "fromRevisionId" to current, "toRevisionId" to next, select = "copied")
    }

    /** 一度に送ると、サーバーのメモリー（-Xmx256m）に入らないので、分けて送る。同じ名前と適用日なら、同じ版になる */
    private fun registerPrices(admin: DemoApi) {
        fun send(kind: String, rows: List<Map<String, Any?>>) = rows.chunked(PRICE_ROWS).forEach {
            admin.mutateLarge("importNationalMasters", "files" to mapOf("name" to NAME, "effectiveFrom" to FROM, kind to it), "NationalMasterFilesInput", select = "id")
        }
        send("medicines", DemoPrices.medicines)
        send("equipment", DemoPrices.equipment)
        send("diseases", DemoDpc.diseases + LocalMasters.fromEnvironment()?.diseases.orEmpty())
        admin.mutate("updateLongListedMedicines", "effectiveFrom" to FROM, "rows" to DemoPrices.longListed, select = "id")
    }

    private const val PRICE_ROWS = 5000
    private const val RULES = 250

    /** [includesPrices] なら、本物の薬と器材の一覧、病名、DPC の分類も入れる。件数が多いので、使わないテストでは入れない */
    fun register(admin: DemoApi, includesPrices: Boolean = false) {
        val files = mapOf(
            "name" to NAME, "effectiveFrom" to FROM, "procedures" to PROCEDURES,
            "medicines" to (MEDICINES + SHOWCASE_MEDICINES).map { mapOf("code" to it.code, "name" to it.name, "unit" to it.unit, "price" to it.price, "dosageForm" to it.form) },
            "diseases" to (DISEASES + SHOWCASE_DISEASES).map { (code, name) -> mapOf("code" to code, "name" to name, "isSpecificDisease" to (name in SPECIFIC_DISEASES)) },
            "comments" to COMMENTS.map { (code, text) -> mapOf("code" to code, "text" to text, "needsValue" to (code == "903")) },
        )
        val revision = admin.mutateLarge("importNationalMasters", "files" to files, "NationalMasterFilesInput", select = "id").recordId
        DemoScore.relationInputs(revision).forEach { admin.mutateLarge("importProcedureRelations", "files" to it, "ProcedureRelationFilesInput", select = "id") }
        if (includesPrices) {
            registerPrices(admin)
            DemoDpc.register(admin, FROM)
        }
        val registered = DemoScore.ruleInputs(revision).chunked(RULES).flatMap { inputs ->
            inputs.zip(admin.mutateLarge("registerCalculationRules", "inputs" to inputs, "[CalculationRuleInput!]", select = "id").values().map { it.recordId })
        }
        fun additionOf(key: String) = registered.single { (input, _) -> input["procedureCode"] == DemoScore.code(key) && input["ruleType"] == "加算" }.second
        registerHintRules(admin, revision, additionOf("B001-3-3"), additionOf("B009"))
        fun orderCost(kind: String, code: String, role: String, basis: String, requirement: String, source: String = SOURCE) = admin.mutate(
            "registerOrderCostRule",
            "input" to mapOf("scoreTableRevisionId" to revision, "orderKind" to kind, "procedureCode" to code, "role" to role, "quantityBasis" to basis, "requirement" to requirement, "source" to source), select = "id",
        )
        orderCost("照射", DemoScore.code("E001/1イ"), "写真診断", "枚数", "撮影の方法=単純撮影\n部位の区分=頭部・胸部・腹部・脊椎", "告示 Ｅ００１ １ イ")
        orderCost("照射", DemoScore.code("E001/1ロ"), "写真診断", "枚数", "撮影の方法=単純撮影\n部位の区分=その他", "告示 Ｅ００１ １ ロ")
        orderCost("照射", DemoScore.code("E002/1ロ"), "撮影", "枚数", "撮影の方法=単純撮影\nデジタル=はい", "告示 Ｅ００２ １ ロ")
        orderCost("照射", DemoScore.code("E/通則4イ"), "電子画像管理加算", "1回", "撮影の方法=単純撮影\nデジタル=はい", "告示 第４部 第１節 通則 ４ イ")
        // 透視、アナログ撮影、特殊撮影、造影剤使用撮影、乳房撮影。点滴と動脈の注入の手技は、量で点数が変わるので登録しない
        orderCost("照射", DemoScore.code("E000"), "透視診断", "1回", "撮影の方法=透視", "告示 Ｅ０００")
        orderCost("照射", DemoScore.code("E002/1イ"), "撮影", "枚数", "撮影の方法=単純撮影\nデジタル=いいえ", "告示 Ｅ００２ １ イ")
        for ((number, method, image) in listOf(Triple("2", "特殊撮影", "1回" to "ロ"), Triple("3", "造影剤使用撮影", "枚数" to "ハ"), Triple("4", "乳房撮影", "1回" to "ニ"))) {
            orderCost("照射", DemoScore.code("E001/$number"), "写真診断", image.first, "撮影の方法=$method", "告示 Ｅ００１ $number")
            for ((letter, digital) in listOf("イ" to "いいえ", "ロ" to "はい")) orderCost("照射", DemoScore.code("E002/$number$letter"), "撮影", image.first, "撮影の方法=$method\nデジタル=$digital", "告示 Ｅ００２ $number $letter")
            orderCost("照射", DemoScore.code("E/通則4${image.second}"), "電子画像管理加算", "1回", "撮影の方法=$method\nデジタル=はい", "告示 第４部 第１節 通則 ４ ${image.second}")
        }
        for ((key, method) in listOf("6イ" to "注腸", "6ロ" to "その他の注入", "7" to "嚥下造影"))
            orderCost("照射", DemoScore.code("E003/$key"), "造影剤注入手技", "1回", "撮影の方法=造影剤使用撮影\n造影の方法=$method", "告示 Ｅ００３ $key")
        for ((key, performance) in listOf("1ロ" to "3 テスラ以上", "2" to "1.5 テスラ以上 3 テスラ未満", "3" to "1 または 2 以外")) orderCost("照射", DemoScore.code("E202/$key"), "撮影", "1回", "撮影の方法=MRI\n装置の性能=$performance", "告示 Ｅ２０２ $key")
        // 脳血管の造影では付かないので、頭部では職員が確かめる（RuledCosts の知らせ）
        orderCost("照射", DemoScore.code("E202/注3"), "造影剤使用加算", "1回", "撮影の方法=MRI\n造影=あり", "告示 Ｅ２０２ 注３")
        // 共同利用施設かどうかは登録していないので、「その他の場合」を算定する
        for ((key, performance) in listOf("1イ（2）" to "128 列以上", "1ロ（2）" to "64 列以上 128 列未満", "1ハ" to "16 列以上 64 列未満", "1ニ" to "4 列以上 16 列未満", "1ホ" to "イからニまで以外"))
            orderCost("照射", DemoScore.code("E200/$key"), "撮影", "1回", "撮影の方法=CT\n装置の性能=$performance", "告示 Ｅ２００ １")
        orderCost("照射", DemoScore.code("E200/注3"), "造影剤使用加算", "1回", "撮影の方法=CT\n造影=あり", "告示 Ｅ２００ 注３")
        for ((name, key) in listOf("新生児" to "新生児加算", "乳幼児" to "乳幼児加算", "幼児" to "幼児加算")) {
            orderCost("照射", DemoScore.code("E002/注2/$key"), "年齢の加算", "1回", "撮影の方法=単純撮影|特殊撮影|造影剤使用撮影|乳房撮影\n年齢の区分=$name", "告示 Ｅ００２ 注２")
            orderCost("照射", DemoScore.code("E/第3節通則4/$name"), "年齢の加算", "1回", "撮影の方法=CT|MRI\n年齢の区分=$name", "告示 第４部 第３節 通則 ４")
        }
        orderCost("照射", DemoScore.code("E/第3節通則3"), "電子画像管理加算", "1回", "撮影の方法=CT|MRI\nデジタル=はい", "告示 第４部 第３節 通則 ３")
        orderCost("照射", DemoScore.code("E203"), "コンピューター断層診断", "1回", "撮影の方法=CT|MRI", "告示 Ｅ２０３")
        orderCost("輸血", DemoScore.code("K920/2イ"), "輸血料", "輸血量の最初の200mL", "製剤の種類=赤血球・全血", "告示 Ｋ９２０ ２ イ")
        orderCost("輸血", DemoScore.code("K920/2ロ"), "輸血料", "輸血量の残り", "製剤の種類=赤血球・全血", "告示 Ｋ９２０ ２ ロ")
        for ((category, section) in listOf("心大血管" to "H000", "脳血管" to "H001", "廃用症候群" to "H001-2", "運動器" to "H002", "呼吸器" to "H003")) for ((key, days) in listOf("1～3日" to "1～3 日", "4日～" to "4～14 日"))
            orderCost("リハビリ", DemoScore.code("$section/注2/$key"), "リハビリの加算", "単位数", "疾患別の区分=$category\n加算=早期（$days）", "告示 $section 注２")
        // 初期と急性期は、疾患別リハビリテーション料と同じ届出の書類で、区分ごとに「有」と届け出る。略称がないので、ここで決めた名前を使う（BR-535）。休日は届出が要らない
        for ((category, section) in listOf("心大血管" to "H000", "脳血管" to "H001", "廃用症候群" to "H001-2", "運動器" to "H002", "呼吸器" to "H003"))
            for ((note, addition, standard) in listOf(Triple(3, "初期", "\n施設基準=初期急性期（$category）"), Triple(4, "急性期", "\n施設基準=初期急性期（$category）"), Triple(5, "休日", "")))
                orderCost("リハビリ", DemoScore.code("$section/注$note"), "リハビリの加算", "単位数", "疾患別の区分=$category\n加算=$addition$standard", "告示 $section 注$note")
        val example = mapOf("source" to "告示 Ａ０００", "kind" to "診療行為の点数", "procedureCodes" to listOf(FIRST_VISIT), "expected" to listOf(mapOf("item" to "点数", "amount" to "291")))
        admin.mutate("confirmRevision", "revisionId" to revision, "examples" to listOf(example), select = "revision { status }")
        fun criterion(notation: String, name: String, formula: String, periodType: String, comparison: String, threshold: String) = admin.mutate(
            "registerFacilityCriterion",
            "input" to mapOf(
                "notation" to notation, "name" to name, "formula" to formula, "periodType" to periodType, "comparison" to comparison, "threshold" to threshold, "rounding" to "なし",
                "toleranceMonths" to 3, "formNumber" to "架空の様式", "effectiveFrom" to FROM,
            ),
            select = "id",
        )
        // 自動で計算する条件と、職員が分子と分母を入れる条件。在院日数は、急性期一般入院料６の基準（基本診療料の施設基準等 第五の二）。紹介率の基準値は架空の値
        criterion(WARD_STANDARD, "平均在院日数", "平均在院日数\n在院した患者の延べ日数÷（新しく入った患者と出た患者の数÷2）", "直近３月", "以下", "21")
        criterion(HOSPITAL_STANDARD, "架空の紹介率", "架空の紹介率\n紹介された患者の数÷初診の患者の数", "直近１月", "以上", "11")
        // 1 食の金額は docs/requirements.md の C-035、加算は BR-183 のテストと同じ値。患者が払う標準負担額は、架空の値
        val fees = listOf("食事（Ⅰ）" to 730, "食事（Ⅱ）" to 596, "特別食" to 76, "食堂" to 50).map { (kind, amount) -> mapOf("kind" to kind, "amount" to "$amount") } +
            listOf("食事（Ⅰ）", "食事（Ⅱ）").map { mapOf("kind" to it, "incomeCategory" to "一般", "amount" to "400") }
        admin.mutate("updateMealFees", "effectiveFrom" to FROM, "rows" to fees, select = "id")
        for (item in ACCIDENT_FEES) admin.mutate("registerAccidentFeeItem", "input" to item, select = "id")
    }
}
