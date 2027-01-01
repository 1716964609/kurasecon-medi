package com.sunlightjetrans.kurasecon.medi

import java.sql.Connection
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.Flyway

/**
 * 前からあるデータを、消さずに新しい形へ移せること。
 * テスト用のデータベースの別のスキーマに古い版の表を作り、データを入れてから、続きの版を流す。患者と病名は、すべて架空
 */
class DataMigrationTest {
    private val url = "jdbc:postgresql://localhost:5432/kurasecon_medi_test"
    private val schema = "data_migration_test"

    private fun <T> connect(use: (Connection) -> T): T = DriverManager.getConnection("$url?currentSchema=$schema,public", "kurasecon_medi", "").use(use)
    private fun run(vararg statements: String) = connect { connection -> connection.createStatement().use { sql -> statements.forEach { sql.execute(it) } } }

    @BeforeTest
    @AfterTest
    fun drop() = run("DROP SCHEMA IF EXISTS $schema CASCADE")

    private fun migrate(target: String) {
        Flyway.configure().dataSource("$url?currentSchema=$schema,public", "kurasecon_medi", "").schemas(schema).target(target).load().migrate()
    }

    /** 一つの医療機関から見える行を、列を「|」でつないで返す */
    private fun rows(institution: Int, query: String): List<String> = connect { connection ->
        connection.createStatement().use { sql ->
            sql.execute("SELECT set_config('app.medical_institution_id', '$institution', false)")
            sql.executeQuery(query).use { rs -> buildList { while (rs.next()) add((1..rs.metaData.columnCount).joinToString("|") { rs.getString(it) ?: "-" }) } }
        }
    }

    /** 医療機関、医師、患者を一つずつ作り、その医療機関のデータを入れる。番号はどれも [id] */
    private fun insert(id: Int, vararg statements: String) = run(
        "SELECT set_config('app.medical_institution_id', '$id', false)",
        "INSERT INTO medical_institution (id, institution_code, name, address, phone_number, is_tax_exempt, is_refill_enabled, skips_zero_invoice, outpatient_documents) " +
            "VALUES ($id, '99$id', '架空病院$id', '架空', '0', false, false, false, '領収書')",
        "INSERT INTO staff (id, medical_institution_id, name, email, role) VALUES ($id, $id, '架空 医師', 'a@example.com', '医師')",
        "INSERT INTO patient (id, medical_institution_id, patient_number, name, kana, sex, is_test) VALUES ($id, $id, 'P1', '架空 患者', 'カクウ', '女', false)",
        *statements,
    )

    private fun order(id: Int, institution: Int, kind: String, start: String) =
        "INSERT INTO orders (id, patient_id, kind, scope, doctor_id, created_by, status, start_date) VALUES ($id, $institution, '$kind', '入院', $institution, $institution, '有効', '$start')"

    @Test
    fun `UC-010 V59 前からある医療機関にも、食事の項目と撮影の装置の最初の一覧が入る`() {
        migrate("58")
        insert(1)
        insert(2)
        migrate("59")
        for (id in 1..2) assertEquals(listOf("40|7|38"), rows(id, "SELECT (SELECT count(*) FROM meal_item), (SELECT count(*) FROM imaging_device), (SELECT count(*) FROM imaging_option)"))
    }

    @Test
    fun `UC-041 V63 加算の対象と急性期の状態を移し、記号に分けられない文字は残す`() {
        migrate("62")
        run("INSERT INTO disease_master (id, code, name, is_specific_disease) VALUES (1, '8000001', '架空の骨折', false)")
        fun detail(order: Int, reason: String, target: String?, state: String?) =
            "INSERT INTO rehabilitation_order_detail (order_id, disease_category, patient_disease_id, start_reason, start_date_for_limit, has_pt, has_ot, has_st, addition_target, acute_state, is_transferred_in) " +
                "VALUES ($order, '運動器', 1, '$reason', '2026-06-01', true, false, false, ${target?.let { "'$it'" } ?: "NULL"}, ${state?.let { "'$it'" } ?: "NULL"}, false)"
        val old = listOf(
            listOf("発症日", "早期リハ", null), listOf("手術日", "急性期リハ", "ア：架空の状態"), listOf("急性増悪日", "急性期リハ", "（エ）感染症の疑い"), listOf("治療開始日", "初期", "アルブミンが低い"),
            listOf("発症日", "対象外", null), listOf("発症日", null, null), listOf("発症日", "急性期リハ", "ウ"),
        )
        insert(
            1, "INSERT INTO patient_disease (id, patient_id, disease_master_id, display_name, is_main, is_suspected, scope, start_date, shows_on_receipt, status) VALUES (1, 1, 1, '架空の骨折', false, false, '入院', '2026-06-01', true, '承認済')",
            *old.flatMapIndexed { i, (reason, target, state) -> listOf(order(i + 1, 1, "リハビリ", "2026-06-0${i + 1}"), detail(i + 1, reason!!, target, state)) }.toTypedArray(),
        )
        migrate("63")
        assertEquals(
            listOf("1|対象|発症日|-", "2|対象|手術日|-", "3|対象|急性増悪日|-", "4|対象|-|アルブミンが低い", "5|対象外|-|-", "6|-|-|-", "7|対象|発症日|-"),
            rows(1, "SELECT order_id, addition_target, addition_start_reason, acute_state FROM rehabilitation_order_detail ORDER BY order_id"),
        )
        assertEquals(listOf("2|ア|f|2026-06-02|-", "3|エ|t|2026-06-03|-", "7|ウ|f|2026-06-07|-"), rows(1, "SELECT order_id, state, is_suspected, started_on, ended_on FROM rehabilitation_acute_period ORDER BY order_id"))
        assertEquals(emptyList(), rows(2, "SELECT id FROM rehabilitation_acute_period UNION ALL SELECT id FROM rehabilitation_order_detail"), "ほかの医療機関からは見えない")
    }

    @Test
    fun `UC-042 V64 文字で入力した食事を、同じ名称の項目に移し、なければ医療機関ごとに作る`() {
        migrate("63")
        fun detail(order: Int, vararg foods: String?) = "INSERT INTO meal_order_detail (order_id, start_timing, is_only_tube_product, is_ended_by_discharge, diet_type, staple_food, side_dish, tube_feeding, drink) " +
            "VALUES ($order, '朝', false, false, ${foods.joinToString { name -> name?.let { "'$it'" } ?: "NULL" }})"
        insert(1, "SELECT add_initial_order_masters(1)", order(1, 1, "食事", "2026-06-01"), detail(1, "糖尿食", "米飯", "架空の軟菜", null, null), order(2, 1, "食事", "2026-06-02"), detail(2, null, null, "架空の軟菜", "架空の軟菜", "牛乳"))
        insert(2, order(3, 2, "食事", "2026-06-01"), detail(3, "架空の治療食", null, "架空の軟菜", null, null))
        migrate("64")
        val names = "SELECT d.order_id, " + listOf("diet", "staple", "side", "tube", "drink").joinToString { "(SELECT name FROM meal_item WHERE id = d.${it}_item_id)" } + " FROM meal_order_detail d ORDER BY d.order_id"
        assertEquals(listOf("1|糖尿食|米飯|架空の軟菜|-|-", "2|-|-|架空の軟菜|架空の軟菜|牛乳"), rows(1, names))
        assertEquals(listOf("3|架空の治療食|-|架空の軟菜|-|-"), rows(2, names))
        val added = "SELECT category, name, is_none, is_special_diet FROM meal_item WHERE name LIKE '架空%' ORDER BY category COLLATE \"C\", name"
        assertEquals(setOf("副食|架空の軟菜|f|f", "経管食|架空の軟菜|f|f"), rows(1, added).toSet())
        assertEquals(2, rows(1, added).size, "同じ名称の項目は一つだけ作る")
        assertEquals(setOf("副食|架空の軟菜|f|f", "治療食|架空の治療食|f|f"), rows(2, added).toSet())
    }

    @Test
    fun `BR-275 V70 前からある診療録の確認の依頼に、依頼した職員が最後に変更した日時が入る`() {
        migrate("69")
        val document = "INSERT INTO clinical_document (id, patient_id, clinical_document_type_id, author_id, content, performed_at, status) VALUES (1, 1, 1, 1, '架空', '2026-06-01T09:00+09:00', '未承認')"
        fun revision(at: String) = "INSERT INTO clinical_document_revision (clinical_document_id, edited_by, edited_at, content) VALUES (1, 1, '2026-06-01T$at+09:00', '架空')"
        insert(
            1, "INSERT INTO clinical_document_type (id, medical_institution_id, name, is_fixed, sort_order) VALUES (1, 1, '架空の分類', false, 1)", document, revision("09:00"), revision("09:30"), revision("11:00"),
            "INSERT INTO confirmation_request (patient_id, clinical_document_id, requested_by, doctor_id, status, decided_at) VALUES (1, 1, 1, 1, '承認済', '2026-06-01T10:00+09:00')",
        )
        migrate("70")
        assertEquals(listOf("09:30"), rows(1, "SELECT to_char(edited_at AT TIME ZONE 'Asia/Tokyo', 'HH24:MI') FROM confirmation_request"))
    }

    @Test
    fun `BR-490 V101 前からある患者の氏名の空白をそろえ、そろえると重なる表記は残す`() {
        migrate("100")
        fun name(id: Int, kind: String, name: String) = "INSERT INTO patient_name (id, patient_id, kind, name, source, confirmed_by, confirmed_at) VALUES ($id, 1, '$kind', '$name', '旅券', 1, now())"
        insert(
            1, "UPDATE patient SET name = ' 架空  患者　', kana = 'カクウ 　カンジャ', former_name = '　'",
            name(1, "ローマ字", "Kakuu　Kanja"), name(2, "漢字", "架空 暁明"), name(3, "漢字", "架空　暁明"), name(4, "通称", "架空  通"), name(5, "通称", "架空 通"),
        )
        insert(2, "UPDATE patient SET name = 'Kakuu 　Kanja', former_name = '架空 𠮷野'")
        migrate("101")
        assertEquals(listOf("架空　患者|カクウ　カンジャ|-"), rows(1, "SELECT name, kana, former_name FROM patient"))
        assertEquals(listOf("1|Kakuu Kanja", "2|架空 暁明", "3|架空　暁明", "4|架空　通", "5|架空 通"), rows(1, "SELECT id, name FROM patient_name ORDER BY id"))
        assertEquals(listOf("Kakuu Kanja|カクウ|架空　𠮷野"), rows(2, "SELECT name, kana, former_name FROM patient"))
    }

    @Test
    fun `BR-277 V73 前からある病棟と病室の版は、同じ名前どうしでつながる`() {
        migrate("72")
        fun ward(id: Int, name: String, from: String, to: String) = "INSERT INTO ward (id, medical_institution_id, name, is_community_care, ward_type, is_dpc, valid_from, valid_to) VALUES ($id, 1, '$name', false, '一般', false, $from, $to)"
        fun room(id: Int, ward: Int, name: String, from: String) = "INSERT INTO room (id, ward_id, name, bed_count, valid_from) VALUES ($id, $ward, '$name', 1, $from)"
        insert(1, ward(1, "架空", "NULL", "'2026-05-31'"), ward(2, "架空", "'2026-06-01'", "NULL"), ward(3, "別の架空", "NULL", "NULL"), room(1, 1, "101", "NULL"), room(2, 2, "101", "'2026-06-01'"), room(3, 3, "101", "NULL"))
        migrate("73")
        assertEquals(listOf("1|-", "2|1", "3|-"), rows(1, "SELECT id, first_version_id FROM ward ORDER BY id"))
        assertEquals(listOf("1|-", "2|1", "3|-"), rows(1, "SELECT id, first_version_id FROM room ORDER BY id"))
    }
}
