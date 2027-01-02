package com.sunlightjetrans.kurasecon.medi.billing

import com.sunlightjetrans.kurasecon.medi.KuraseconTest
import com.sunlightjetrans.kurasecon.medi.Masters
import com.sunlightjetrans.kurasecon.medi.TestApp
import com.sunlightjetrans.kurasecon.medi.User
import com.sunlightjetrans.kurasecon.medi.demo.DemoApi
import com.sunlightjetrans.kurasecon.medi.demo.DemoPrices
import com.sunlightjetrans.kurasecon.medi.demo.DemoScore
import com.sunlightjetrans.kurasecon.medi.demo.LocalMasters
import com.sunlightjetrans.kurasecon.medi.demo.Transport
import com.sunlightjetrans.kurasecon.medi.karte.SimulatedIdentityProvider
import com.sunlightjetrans.kurasecon.medi.order.EquipmentMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import com.sunlightjetrans.kurasecon.medi.recordId
import com.sunlightjetrans.kurasecon.medi.rows
import com.sunlightjetrans.kurasecon.medi.text
import java.math.RoundingMode
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.junit.Assume.assumeTrue
import tools.jackson.databind.JsonNode

/** 手元のフォルダ（backend/local-masters）にある国のファイルの、全件の取り込み。フォルダがなければ飛ばす。ファイルの中身は、答えに出さない */
class Uc004LocalMastersTest : KuraseconTest() {
    private val folder = Path.of("local-masters")
    private val random = Random(15)
    private val date = LocalDate.parse("2026-06-15")

    private fun local(): LocalMasters {
        val isPresent = Files.isDirectory(folder.resolve("tensuhyo"))
        if (!isPresent) println("backend/local-masters に国のファイルがないので、全件の取り込みの確認を飛ばしました")
        assumeTrue(isPresent)
        return LocalMasters(folder)
    }

    private fun apiOf(user: User): DemoApi {
        val token = guest.mutate("login", "email" to user.email, "password" to user.password, "otp" to SimulatedIdentityProvider.currentOtp(user.otpSecret), select = "accessToken").text("accessToken")
        return DemoApi(Transport(TestApp::sendWith), token, user.institutionId)
    }

    /** 国のファイルを全件入れた場面 */
    private inner class LocalScene(val local: LocalMasters) : VisitScene(this@Uc004LocalMastersTest) {
        override val medicines = emptyList<Long>()

        init {
            val api = apiOf(clerk)
            val files = mapOf("name" to "手元の版", "effectiveFrom" to "2026-06-01", "procedures" to local.procedures)
            val revision = api.mutateLarge("importNationalMasters", "files" to files, "NationalMasterFilesInput", select = "id").recordId
            local.relationInputs(revision).forEach { api.mutateLarge("importProcedureRelations", "files" to it, "ProcedureRelationFilesInput", select = "id") }
            val (code, points) = local.procedures.first { it["pointType"] == "点数" }.let { it.getValue("code") as String to it.getValue("points") }
            Masters.confirm(clerk, revision, code, points.toString().toBigDecimal().toInt())
            at("2026-06-15T09:00")
        }

        fun bill(vararg items: Pair<String, Int>): JsonNode {
            val session = visit(clinic.patient(), "2026-06-15T10:00:00+09:00")
            request(session, *items.map { (code, quantity) -> mapOf("procedureCode" to code, "quantity" to quantity) }.toTypedArray())
            finish(session)
            return accounting(session)
        }

        /** 一つの算定単位に入れる */
        fun billTogether(first: String, second: String) = bill(first to 1).let { view ->
            act("addCalculationItems", "calculationUnitId" to view["units"].rows.first()["unit"].recordId, "items" to listOf(mapOf("procedureCode" to second)))
        }

        fun warningsOf(view: JsonNode) = view.messages("黄") + view.messages("青")
        fun isExcluded(view: JsonNode, name: String) = view.items().filter { it.text("name") == name }.all { it.text("isExcluded") == "true" }
    }

    @Test
    fun `UC-004 国のマスターと電子点数表を、もとの形のまま全件取り込む`() {
        val local = local()
        val codes = local.procedures.map { it.getValue("code") as String }
        // 件数は、別に配られている電子点数表の補助マスターと合うことで確かめる
        assertEquals(local.countOf("01"), codes.toSet().size)
        assertEquals(codes.size, codes.toSet().size)
        println("国のマスター ${codes.size} 件。手で点数を入れる項目 ${local.procedures.count { it["pointType"] == "手入力" }} 件")

        LocalScene(local)
        val stored = transaction { MasterCatalog().proceduresOn(codes, date) }
        assertEquals(codes.size, stored.size)
        val wrong = local.procedures.shuffled(random).take(200).count { row ->
            val record = stored.getValue(row.getValue("code") as String)
            record.name != row["name"] || record.points.compareTo((row["points"] as String).toBigDecimal()) != 0 || record.pointType.name != row["pointType"]
        }
        assertEquals(0, wrong, "決まった乱数で選んだ 200 件の、コード、名前、点数、種類")
        val counts = transaction { listOf(ProcedureExclusionTable, ProcedureBundleTable, ProcedureBundleMemberTable, ProcedureCountLimitTable, ProcedureWardFeeTable, ProcedureWardAdditionTable).map { it.selectAll().count().toInt() } }
        println("電子点数表：背反 ${counts[0]}、包括 ${counts[1]}、含まれる項目 ${counts[2]}、回数 ${counts[3]}、入院料 ${counts[4]}、入院料の加算 ${counts[5]}")
        assertEquals(EXCLUSIONS.sumOf { local.countOf(it) } / 2, counts[0])
        assertEquals(local.countOf("02"), counts[2])
        assertEquals(local.countOf("04"), counts[5])
        assertTrue(counts.all { it > 0 })
    }

    @Test
    fun `UC-004 国の医薬品と特定器材のマスターを、もとの形のまま全件取り込む`() {
        val local = local()
        if (!local.hasPrices) println("backend/local-masters に医薬品と特定器材のファイルがないので、確認を飛ばしました")
        assumeTrue(local.hasPrices)
        val user = clinic().admin
        val api = apiOf(user)
        for ((kind, rows) in listOf("medicines" to local.medicines, "equipment" to local.equipment)) rows.chunked(5000).forEach {
            api.mutateLarge("importNationalMasters", "files" to mapOf("name" to "手元の版", "effectiveFrom" to "2026-06-01", kind to it), "NationalMasterFilesInput", select = "id")
        }
        val stored = transaction { MedicineMasterTable.selectAll().count().toInt() to EquipmentMasterTable.selectAll().count().toInt() }
        fun lines(prefix: String) = Files.list(folder).use { files -> files.filter { it.fileName.toString().startsWith(prefix) }.toList() }.single().let { Files.readAllLines(it, Charset.forName("windows-31j")).size }
        println("国のマスター：医薬品 ${stored.first} 件（ほかに、薬価でないもの ${local.medicinesWithoutPrice} 件）、器材 ${stored.second} 件")
        assertEquals(lines("y_") to lines("t_"), stored.first + local.medicinesWithoutPrice to stored.second)
        // 薬価基準から自分で作った一覧と、両方にある薬の価格が合う
        val official = local.medicines.associate { it.getValue("code") to (it["price"] as String).toBigDecimal() }
        // 「１シート」ごとの薬価は、1 錠の価格に直していないので比べない
        val both = DemoPrices.medicines.filter { it["code"] in official && it["unit"] != "シート" }
        assertTrue(both.size > 10_000)
        assertEquals(0, both.count { (it["price"] as String).toBigDecimal().compareTo(official.getValue(it["code"] as String)) != 0 }, "価格の違う薬")
        val prices = local.equipment.associate { it.getValue("code") to (it["price"] as String).toBigDecimal() }
        val materials = DemoPrices.equipment.filter { it["code"] in prices }
        assertTrue(materials.size > 800)
        assertEquals(0, materials.count { (it["price"] as String).toBigDecimal().compareTo(prices.getValue(it["code"] as String)) != 0 }, "価格の違う器材")
    }

    @Test
    fun `UC-058 電子点数表から選んだ組を会計に入れると、表のとおりに知らせ、含まれる項目は点数に入らない`() {
        val scene = LocalScene(local())
        val inputs = scene.local.relationInputs(0).toList()
        fun rows(name: String) = inputs.flatMap { (it[name] as? List<*>).orEmpty() }.map { @Suppress("UNCHECKED_CAST") (it as Map<String, Any?>) }
        val names = scene.local.procedures.associate { it.getValue("code") as String to it.getValue("name") as String }
        // 手で点数を入れるもの、割合、減点は、元の項目がないと会計にならないので除く
        val plain = scene.local.procedures.filter { it["pointType"] == "点数" && it["stepSize"] == null }.map { it["code"] }.toSet()
        fun warnings(view: JsonNode) = scene.warningsOf(view)
        fun JsonNode.isExcluded(name: String) = scene.isExcluded(this, name)

        val members = rows("bundleMembers").groupBy { it["groupCode"] }
        for (period in listOf("日", "月", "同時", "週")) {
            val pairs = rows("exclusions").filter { it["period"] == period && it["procedureCode"] in plain && it["otherCode"] in plain }
            val picked = listOf("この項目", "相手", "どちらか").flatMap { kept -> pairs.filter { it["kept"] == kept }.shuffled(random).take(4) }.take(10)
            val missed = picked.count { pair ->
                val (one, other) = names.getValue(pair["procedureCode"] as String) to names.getValue(pair["otherCode"] as String)
                val view = scene.bill(pair["procedureCode"] as String to 1, pair["otherCode"] as String to 1)
                // 含まれる項目の表にもある組は、点数に入らないことで示す
                warnings(view).none { one in it && other in it } && !view.isExcluded(one) && !view.isExcluded(other)
            }
            assertEquals(0, missed, "$period の背反 ${picked.size} 組")
            assertEquals(10, picked.size, period)
        }

        val bundles = rows("bundles").filter { it["procedureCode"] in plain }.shuffled(random).mapNotNull { bundle ->
            members.getValue(bundle["groupCode"]).filter { it["hasException"] == false && it["procedureCode"] in plain && it["procedureCode"] != bundle["procedureCode"] }.randomOrNull(random)?.let { bundle["procedureCode"] as String to it["procedureCode"] as String }
        }.take(10)
        val counted = bundles.count { (container, included) ->
            val view = scene.bill(container to 1, included to 1)
            // 互いに含み合う組は、点数を変えずに知らせる
            !view.isExcluded(names.getValue(included)) && warnings(view).none { "含まれることがあります" in it }
        }
        assertEquals(10 to 0, bundles.size to counted, "含まれる項目 10 組")

        for (unit in listOf("日", "週", "月")) {
            val limits = rows("countLimits").filter { it["unit"] == unit && it["procedureCode"] in plain && (it["maxCount"] as Int) < 20 }.shuffled(random).take(5)
            val missed = limits.count { limit ->
                val max = limit["maxCount"] as Int
                fun told(quantity: Int) = warnings(scene.bill(limit["procedureCode"] as String to quantity)).any { "$max 回までです" in it && names.getValue(limit["procedureCode"] as String) in it }
                !told(max + 1) || told(max)
            }
            assertEquals(5 to 0, limits.size to missed, "1 $unit の回数")
        }
    }

    @Test
    fun `BR-153 国のマスターの、金額ときざみ値の項目を計算する`() {
        val scene = LocalScene(local())
        fun sumOf(row: Map<String, Any?>, quantity: Int) = scene.bill(row.getValue("code") as String to quantity).text("totalPoints")!!.toInt()
        val amount = scene.local.procedures.filter { it["pointType"] == "金額" && (it["points"] as String).toBigDecimal().signum() > 0 }.random(random)
        assertEquals((amount["points"] as String).toBigDecimal().divide(10.toBigDecimal(), 0, RoundingMode.HALF_UP).toInt(), sumOf(amount, 1))
        val stepped = scene.local.procedures.filter { it["pointType"] == "点数" && it["stepSize"] != null && (it["stepFrom"] as Int) + 2 * (it["stepSize"] as Int) <= it["stepTo"] as Int && it["stepFrom"] as Int > 0 }.random(random)
        val base = (stepped["points"] as String).toBigDecimal()
        val step = (stepped["stepPoints"] as String).toBigDecimal()
        val from = stepped["stepFrom"] as Int
        assertEquals((base + step + step).setScale(0, RoundingMode.HALF_UP).toInt(), sumOf(stepped, from + 2 * (stepped["stepSize"] as Int)))
    }

    @Test
    fun `BR-504 国のマスターの、割合の加算と減算、減点の項目を計算する`() {
        val scene = LocalScene(local())
        val plain = scene.local.procedures.filter { it["pointType"] == "点数" && it["stepSize"] == null && (it["points"] as String).toBigDecimal() >= 500.toBigDecimal() }.groupBy { it["categoryCode"] }
        fun Map<String, Any?>.points() = (this["points"] as String).toBigDecimal()
        for (type in listOf("割合加算", "割合減算", "減点")) {
            val row = scene.local.procedures.filter { it["pointType"] == type && it["categoryCode"] in plain && it.points() < 400.toBigDecimal() }.random(random)
            val base = plain.getValue(row["categoryCode"]).random(random)
            val changed = if (type == "減点") row.points() else (base.points() * row.points()).movePointLeft(2).setScale(0, RoundingMode.HALF_UP)
            val expected = if (type == "割合加算") base.points() + changed else base.points() - changed
            assertEquals(expected.toInt(), scene.billTogether(base.getValue("code") as String, row.getValue("code") as String).text("totalPoints")!!.toInt(), type)
        }
    }

    @Test
    fun `BR-518 告示から作った、入院料ごとに算定できる加算の表が、電子点数表と合う`() {
        val local = local()
        fun pairsOf(inputs: Sequence<Map<String, Any?>>): Map<String, Set<String>> {
            val all = inputs.toList()
            fun rows(name: String) = all.flatMap { (it[name] as? List<*>).orEmpty() }.map { @Suppress("UNCHECKED_CAST") (it as Map<String, Any?>) }
            val additions = rows("wardAdditions").groupBy({ it["groupCode"] }, { it["procedureCode"] as String })
            return rows("wardFees").groupBy({ it["procedureCode"] as String }, { additions[it["groupCode"]].orEmpty() }).mapValues { it.value.flatten().toSet() }
        }
        val (own, official) = pairsOf(DemoScore.noticeRelationInputs(0)) to pairsOf(local.relationInputs(0))
        val fees = own.keys intersect official.keys
        // 片方の表にしかない加算のコード（見本のコードと、告示から一つにまとめた項目）は比べない
        val known = own.values.flatten().toSet() intersect official.values.flatten().toSet()
        val both = fees.sumOf { (own.getValue(it) intersect official.getValue(it) intersect known).size }
        val onlyOwn = fees.sumOf { ((own.getValue(it) intersect known) - official.getValue(it)).size }
        val onlyOfficial = fees.sumOf { ((official.getValue(it) intersect known) - own.getValue(it)).size }
        println("入院料 ${fees.size} 件と加算 ${known.size} 件の組：両方にある $both、告示から作った表だけ $onlyOwn、電子点数表だけ $onlyOfficial")
        // 告示 Ａ３０８ 注３ などは、入退院支援加算１を「ロ」に限っているので、「イ」は告示のとおり入れない。告示の表だけにある組は、加算の側の条件（入院の初日だけ、など）で付かないもの
        val unexpected = fees.flatMap { fee -> (official.getValue(fee) intersect known) - own.getValue(fee) }.toSet()
        assertEquals(setOf(DemoScore.code("A246/1イ")), unexpected)
        assertTrue(both > 1000)
    }

    @Test
    fun `UC-063 UC-064 通知から決めた、DPC の点数に含まれる項目が、国のマスターと合う`() {
        val official = local().procedures.associateBy { it["code"] as String }
        // 外来だけの項目は、DPC の病棟で算定しないので比べない
        val pairs = DemoScore.procedures.mapNotNull { own -> official[own["code"]]?.let { own to it } }.filter { (own, other) -> own["isDpcBundled"] != null && other["isDpcBundled"] != null && own["setting"] != "外来" && other["setting"] != "外来" }
        val different = pairs.filter { (own, other) -> own["isDpcBundled"] != other["isDpcBundled"] }
        println("DPC の点数に含まれるか：${pairs.size} 件のうち、違い ${different.size} 件（${different.groupingBy { (own, _) -> (own["sectionCode"] as? String).orEmpty().take(1) }.eachCount()}）")
        assertTrue(pairs.size > 4000)
        assertTrue(different.size * 100 < pairs.size * 5)
    }

    private companion object {
        val EXCLUSIONS = listOf("03-1", "03-2", "03-3", "03-4")
    }
}
