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

    /** DPC を試す病名。ICD10 のコードも分類も架空 */
    const val DPC_DISEASE = "206"
    const val SURGERY = "52"
    const val STRONG_TREATMENT = "42"

    /** 算定ナビを試す病名と検査（UC-090 の確認の例） */
    const val HYPERTENSION = "201"
    const val TUMOR = "207"
    const val TUMOR_MARKER = "62"
    const val MONTHLY_TEST = "63"
    const val ANEMIA_TEST = "64"
    private const val TUMOR_CARE = "31"

    /** 施設基準の略称。病棟ごとに届け出るものと、病院全体のもの */
    const val WARD_STANDARD = "架空入院"
    const val HOSPITAL_STANDARD = "架空連携"

    private fun procedure(code: String, name: String, points: Int, category: String, section: String? = null) =
        mapOf("code" to code, "name" to "架空の$name", "points" to "$points", "categoryCode" to category, "sectionCode" to section)

    private val PROCEDURES = listOf(
        procedure(STRONG_TREATMENT, "強い処置", 1200, "400", "J999") + ("isDpcBundled" to false), procedure(SURGERY, "骨をつなぐ手術", 9000, "500", "K999"),
        procedure(TUMOR_CARE, "腫瘍の管理料", 250, "130"),
        procedure(TUMOR_MARKER, "腫瘍マーカー検査", 110, "600"), procedure(MONTHLY_TEST, "月 1 回までの検査", 75, "600"), procedure(ANEMIA_TEST, "貧血の検査", 40, "600"),
        procedure("90", "一般病棟入院基本料", 1500, "900"), procedure("91", "地域包括ケア入院料", 2500, "920"),
        procedure("92", "回復期リハ病棟入院料", 2100, "920"), procedure("93", "療養病棟入院基本料（医療区分 1）", 900, "900"), procedure("94", "療養病棟入院基本料（医療区分 2）", 1300, "900"),
        procedure("95", "療養病棟入院基本料（医療区分 3）", 1700, "900"),
    ) + DemoScore.procedures

    /** ルールの条件。入院料は、病棟の種別で決める。療養病棟は、医療区分でも分ける（BR-068） */
    private val REQUIREMENTS = listOf("90" to "入外=入院\n病棟の種別=一般", "91" to "病棟の種別=地域包括ケア", "92" to "病棟の種別=回復期リハ") +
        listOf("93", "94", "95").mapIndexed { i, code -> code to "病棟の種別=療養\n医療区分=${i + 1}" }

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

    private val DISEASES = listOf(HYPERTENSION to "架空の高血圧症", "202" to "架空の肺炎", "203" to "架空の大腿骨骨折", "204" to "架空のかぜ", "205" to "架空の打撲と捻挫", DPC_DISEASE to "架空の股関節の病気", TUMOR to "架空の悪性腫瘍", "208" to "架空の貧血")

    /** 見せるための患者の病名。名前は本物で、コードは見本のもの。ICD10 は決めていない */
    private val SHOWCASE_DISEASES = listOf("肺炎", "2型糖尿病", "高血圧症", "大腿骨頸部骨折", "骨粗鬆症", "脂質異常症", "感染性粉瘤", "気管支喘息", "アトピー性皮膚炎", "帯状疱疹").mapIndexed { i, name -> "${211 + i}" to name }

    /** 特掲診療料の施設基準等の別表第一にある病気（悪性新生物、喘息）に当たるもの */
    private val SPECIFIC_DISEASES = setOf("架空の悪性腫瘍", "気管支喘息")

    fun diseaseCode(name: String): String = SHOWCASE_DISEASES.single { it.second == name }.first

    private const val DPC_ICD10 = "X999"
    private const val DPC_MAJOR = "999999"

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

    /** UC-008：架空の疾病の、手術なし、手術なしで処置あり、手術ありの 3 分類 */
    private fun importDpc(admin: DemoApi) {
        fun classification(branch: String, name: String, points: Int) =
            mapOf("code" to "${DPC_MAJOR}xx$branch", "diseaseName" to "架空の股関節の病気（$name）", "day1" to 5, "day2" to 12, "day3" to 30, "points1" to points, "points2" to points - 700, "points3" to points - 1100)
        fun definition(kind: String, code: String, name: String, flag: String) = mapOf("majorCode" to DPC_MAJOR, "kind" to kind, "code" to code, "name" to name, "branchFlag" to flag)
        val files = mapOf(
            "effectiveFrom" to FROM,
            "classifications" to listOf(classification("99x0xx", "手術なし", 2500), classification("99x1xx", "手術なし、処置あり", 2900), classification("01xxxx", "手術あり", 3300)),
            "definitions" to listOf(definition("ICD", DPC_ICD10, "架空の股関節の病気", "0"), definition("手術", "K999", "架空の骨をつなぐ手術", "01"), definition("手術・処置等２", "J999", "架空の強い処置", "1")),
        )
        admin.mutate("importDpcMasters", "files" to files, select = "classifications")
    }

    /** 算定ナビの手がかりが出るルールと、必要な記載。確定する前に登録する（UC-093） */
    private fun registerHintRules(admin: DemoApi, revision: Long, lifestyleCare: Long, referral: Long) {
        fun rule(code: String, type: String, vararg more: Pair<String, Any?>) =
            admin.mutate("registerCalculationRule", "input" to mapOf("scoreTableRevisionId" to revision, "procedureCode" to code, "ruleType" to type, "source" to SOURCE, *more), select = "id").recordId
        fun require(rule: Long, role: String, name: String, vararg keywords: String) = admin.mutate(
            "saveRecordRequirement",
            "input" to mapOf("calculationRuleId" to rule, "role" to role, "name" to name, "keywords" to keywords.joinToString("\n"), "recordKind" to "診療録", "responsibleRole" to "医師", "source" to SOURCE), select = "id",
        )
        require(rule(TUMOR_CARE, "加算", "requirement" to "実施=$TUMOR_MARKER\n病名=架空の悪性腫瘍", "needsRecord" to true), "必要な記載", "検査の結果と治療計画の要点", "治療計画", "治療方針")
        rule(MONTHLY_TEST, "算定回数", "unit" to "月", "maxCount" to 1)
        require(lifestyleCare, "行ったことを示す語句", "療養計画書", "療養計画書")
        require(referral, "行ったことを示す語句", "診療情報提供書", "診療情報提供書を作成", "診療情報提供書を渡", "紹介状を書", "紹介状を作成", "紹介状を渡")
        rule(ANEMIA_TEST, "病名", "requirement" to "病名=架空の貧血")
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
        admin.mutate("updateLongListedMedicines", "effectiveFrom" to FROM, "rows" to DemoPrices.longListed, select = "id")
    }

    private const val PRICE_ROWS = 5000

    /** [includesPrices] なら、本物の薬と器材の一覧も入れる。件数が多いので、使わないテストでは入れない */
    fun register(admin: DemoApi, includesPrices: Boolean = false) {
        val files = mapOf(
            "name" to NAME, "effectiveFrom" to FROM, "procedures" to PROCEDURES,
            "medicines" to (MEDICINES + SHOWCASE_MEDICINES).map { mapOf("code" to it.code, "name" to it.name, "unit" to it.unit, "price" to it.price, "dosageForm" to it.form) },
            "diseases" to (DISEASES + SHOWCASE_DISEASES).map { (code, name) -> mapOf("code" to code, "name" to name, "isSpecificDisease" to (name in SPECIFIC_DISEASES), "icd10Code" to DPC_ICD10.takeIf { code == DPC_DISEASE }) },
            "comments" to COMMENTS.map { (code, text) -> mapOf("code" to code, "text" to text, "needsValue" to (code == "903")) },
        )
        val revision = admin.mutateLarge("importNationalMasters", "files" to files, "NationalMasterFilesInput", select = "id").recordId
        DemoScore.relationInputs(revision).forEach { admin.mutateLarge("importProcedureRelations", "files" to it, "ProcedureRelationFilesInput", select = "id") }
        if (includesPrices) registerPrices(admin)
        for ((code, requirement) in REQUIREMENTS) {
            val rule = mapOf("scoreTableRevisionId" to revision, "procedureCode" to code, "ruleType" to "加算", "requirement" to requirement, "source" to SOURCE)
            admin.mutate("registerCalculationRule", "input" to rule, select = "id")
        }
        val registered = DemoScore.ruleInputs(revision).map { it to admin.mutate("registerCalculationRule", "input" to it, select = "id").recordId }
        fun additionOf(key: String) = registered.single { (input, _) -> input["procedureCode"] == DemoScore.code(key) && input["ruleType"] == "加算" }.second
        registerHintRules(admin, revision, additionOf("B001-3-3"), additionOf("B009"))
        importDpc(admin)
        fun orderCost(kind: String, code: String, role: String, basis: String, requirement: String, source: String = SOURCE) = admin.mutate(
            "registerOrderCostRule",
            "input" to mapOf("scoreTableRevisionId" to revision, "orderKind" to kind, "procedureCode" to code, "role" to role, "quantityBasis" to basis, "requirement" to requirement, "source" to source), select = "id",
        )
        orderCost("照射", DemoScore.code("E001/1イ"), "写真診断", "枚数", "撮影の方法=単純撮影\n部位の区分=頭部・胸部・腹部・脊椎", "告示 Ｅ００１ １ イ")
        orderCost("照射", DemoScore.code("E001/1ロ"), "写真診断", "枚数", "撮影の方法=単純撮影\n部位の区分=その他", "告示 Ｅ００１ １ ロ")
        orderCost("照射", DemoScore.code("E002/1ロ"), "撮影", "枚数", "撮影の方法=単純撮影\nデジタル=はい", "告示 Ｅ００２ １ ロ")
        orderCost("照射", DemoScore.code("E/通則4イ"), "電子画像管理加算", "1回", "撮影の方法=単純撮影\nデジタル=はい", "告示 第４部 第１節 通則 ４ イ")
        // 共同利用施設かどうかは登録していないので、「その他の場合」を算定する
        for ((key, performance) in listOf("1イ（2）" to "128 列以上", "1ロ（2）" to "64 列以上 128 列未満", "1ハ" to "16 列以上 64 列未満", "1ニ" to "4 列以上 16 列未満", "1ホ" to "イからニまで以外"))
            orderCost("照射", DemoScore.code("E200/$key"), "撮影", "1回", "撮影の方法=CT\n装置の性能=$performance", "告示 Ｅ２００ １")
        orderCost("照射", DemoScore.code("E200/注3"), "造影剤使用加算", "1回", "撮影の方法=CT\n造影=あり", "告示 Ｅ２００ 注３")
        orderCost("照射", DemoScore.code("E/第3節通則3"), "電子画像管理加算", "1回", "撮影の方法=CT\nデジタル=はい", "告示 第４部 第３節 通則 ３")
        orderCost("照射", DemoScore.code("E203"), "コンピューター断層診断", "1回", "撮影の方法=CT", "告示 Ｅ２０３")
        orderCost("輸血", DemoScore.code("K920/2イ"), "輸血料", "輸血量の最初の200mL", "製剤の種類=赤血球・全血", "告示 Ｋ９２０ ２ イ")
        orderCost("輸血", DemoScore.code("K920/2ロ"), "輸血料", "輸血量の残り", "製剤の種類=赤血球・全血", "告示 Ｋ９２０ ２ ロ")
        for ((category, section) in listOf("心大血管" to "H000", "脳血管" to "H001", "廃用症候群" to "H001-2", "運動器" to "H002", "呼吸器" to "H003")) for ((key, days) in listOf("1～3日" to "1～3 日", "4日～" to "4～14 日"))
            orderCost("リハビリ", DemoScore.code("$section/注2/$key"), "リハビリの加算", "単位数", "疾患別の区分=$category\n加算=早期（$days）", "告示 $section 注２")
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
        // 自動で計算する条件と、職員が分子と分母を入れる条件。基準値は架空の値
        criterion(WARD_STANDARD, "架空の在院日数", "平均在院日数\n在院した患者の延べ日数÷（新しく入った患者と出た患者の数÷2）", "直近３月", "以下", "99")
        criterion(HOSPITAL_STANDARD, "架空の紹介率", "架空の紹介率\n紹介された患者の数÷初診の患者の数", "直近１月", "以上", "11")
        // 1 食の金額は docs/requirements.md の C-035、加算は BR-183 のテストと同じ値。患者が払う標準負担額は、架空の値
        val fees = listOf("食事（Ⅰ）" to 730, "食事（Ⅱ）" to 596, "特別食" to 76, "食堂" to 50).map { (kind, amount) -> mapOf("kind" to kind, "amount" to "$amount") } +
            listOf("食事（Ⅰ）", "食事（Ⅱ）").map { mapOf("kind" to it, "incomeCategory" to "一般", "amount" to "400") }
        admin.mutate("updateMealFees", "effectiveFrom" to FROM, "rows" to fees, select = "id")
        for (item in ACCIDENT_FEES) admin.mutate("registerAccidentFeeItem", "input" to item, select = "id")
    }
}
