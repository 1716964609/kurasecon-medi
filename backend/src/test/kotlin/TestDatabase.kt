package com.sunlightjetrans.kurasecon.medi

import com.sunlightjetrans.kurasecon.medi.billing.ConfirmedRuleStore
import java.sql.Connection
import java.sql.DriverManager
import java.sql.Statement

/**
 * テストごとに、データベース kurasecon_medi_test を、決まった状態に戻す。
 * 国のマスターと算定ルールのように、すべての医療機関に共通の表は、全件を入れると 7 秒かかる。一度入れたら別のスキーマに写しておき、変わっていなければそのまま、変わっていれば写しから戻す
 */
internal object TestDatabase {
    const val URL = "jdbc:postgresql://localhost:5432/kurasecon_medi_test"
    private const val USER = "kurasecon_medi"

    /** この設定が on の接続だけが、すべての医療機関の行を見られる。アプリは使わない */
    private const val KEEPER = "test.keeper"
    private const val COPY_PREFIX = "test_copy_"

    /** 消した行の跡がたまると遅くなるので、この回数ごとに、表のファイルから作り直す */
    private const val CLEARS_BEFORE_TRUNCATE = 50

    fun <T> connect(use: (Statement) -> T): T = open().use { c -> c.createStatement().use(use) }

    private fun open(): Connection = DriverManager.getConnection(URL, USER, "").also { check(it.catalog == "kurasecon_medi_test") }

    /** 準備のための接続。文の組み立てを覚えておくので、使い続ける */
    private val keeper: Statement by lazy { open().createStatement().also { it.execute("SET $KEEPER = 'on'") } }

    private fun names(query: String): List<String> = keeper.executeQuery(query).use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }

    val tables: List<String> by lazy { names("SELECT tablename FROM pg_tables WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history' ORDER BY 1") }

    /** すべての医療機関に共通の表。医療機関ごとの表には、行単位の制限がある（NFR-011） */
    private val shared: List<String> by lazy {
        names("SELECT tablename FROM pg_tables WHERE schemaname = 'public' AND NOT rowsecurity AND tablename NOT IN ('flyway_schema_history', 'ai_usage') ORDER BY 1").also { found ->
            val outside = names("SELECT DISTINCT confrelid::regclass FROM pg_constraint WHERE contype = 'f' AND conrelid::regclass::text IN (${quoted(found)}) AND confrelid::regclass::text NOT IN (${quoted(found)})")
            check(outside.isEmpty()) { "共通の表が、医療機関ごとの表を指している：$outside" }
        }
    }

    /** 書き足すだけの表は、DELETE できない */
    private val appendOnly: List<String> by lazy { names("SELECT DISTINCT tgrelid::regclass FROM pg_trigger WHERE NOT tgisinternal AND tgname NOT LIKE 'test_%'") }

    private fun quoted(names: Collection<String>) = names.ifEmpty { listOf("") }.joinToString { "'$it'" }

    /** アプリを起動する前に、前に動かしたときのものを消す */
    fun drop() = connect { sql ->
        val copies = sql.executeQuery("SELECT nspname FROM pg_namespace WHERE nspname LIKE 'test\\_%'").use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }
        for (name in copies + "public") sql.execute("DROP SCHEMA $name CASCADE")
        sql.execute("CREATE SCHEMA public")
    }

    /** アプリが表を作った後に、準備のための許可と、共通の表が変わったことを知るためのトリガーを付ける */
    fun install() {
        keeper.execute("CREATE SCHEMA test_support; CREATE SEQUENCE test_support.changes")
        keeper.execute("CREATE FUNCTION test_support.changed() RETURNS trigger LANGUAGE plpgsql AS \$\$ BEGIN PERFORM nextval('test_support.changes'); RETURN NULL; END \$\$")
        for (table in tables - shared.toSet()) keeper.execute("CREATE POLICY test_keeper ON $table USING (current_setting('$KEEPER', true) = 'on')")
        for (table in shared) keeper.execute("CREATE TRIGGER test_changed AFTER INSERT OR UPDATE OR DELETE OR TRUNCATE ON $table FOR EACH STATEMENT EXECUTE FUNCTION test_support.changed()")
    }

    private fun changes(): Long = names("SELECT last_value FROM test_support.changes").single().toLong()

    /** 共通の表に入っている写しの名前と、入れたときの変更の回数。写しでなければ null */
    private var loaded: Pair<String, Long>? = null
    private var clears = 0

    val isLoaded get() = loaded != null

    fun hasLoaded(name: String) = loaded == name to changes()

    /** すべての表を空にする。共通の表に、変わっていない [kept] の写しが入っていれば、それだけは残す */
    fun clear(kept: String? = null) {
        if (kept != null && hasLoaded(kept)) return clearOthers()
        if (loaded != null) truncate(tables) else empty(tables)
        loaded = null
        ConfirmedRuleStore.clear()
    }

    /** 共通の表だけを残す */
    private fun clearOthers() = empty(tables - shared.toSet())

    private fun empty(targets: List<String>) {
        if (++clears % CLEARS_BEFORE_TRUNCATE == 0) return truncate(targets)
        val (kept, deleted) = targets.partition { it in appendOnly }
        // 一つの文にまとめると、外部キーは文の終わりに調べられるので、消す順番を気にしなくてよい
        inTransaction {
            if (kept.isNotEmpty()) keeper.execute("TRUNCATE ${kept.joinToString()}")
            keeper.execute(deleted.withIndex().joinToString(", ", "WITH ", " SELECT 1") { (i, table) -> "d$i AS (DELETE FROM $table)" })
            restart(targets)
        }
    }

    private fun truncate(targets: List<String>) {
        keeper.execute("TRUNCATE ${targets.joinToString()} RESTART IDENTITY")
    }

    private val sequences: Map<String, String> by lazy {
        keeper.executeQuery("SELECT refobjid::regclass, objid::regclass FROM pg_depend JOIN pg_class ON pg_class.oid = objid WHERE relkind = 'S' AND deptype = 'i' AND refobjid::regclass::text IN (${quoted(tables)})")
            .use { rows -> buildMap { while (rows.next()) put(rows.getString(1), rows.getString(2)) } }
    }

    private fun restart(targets: List<String>) {
        val used = targets.mapNotNull(sequences::get)
        keeper.execute("SELECT setval(name, 1, false) FROM (SELECT format('%I.%I', schemaname, sequencename) AS name FROM pg_sequences WHERE schemaname = 'public' AND last_value IS NOT NULL AND sequencename IN (${quoted(used)})) used")
    }

    private fun inTransaction(block: () -> Unit) {
        keeper.connection.autoCommit = false
        try {
            block()
            keeper.connection.commit()
        } catch (e: Exception) {
            keeper.connection.rollback()
            throw e
        } finally {
            keeper.connection.autoCommit = true
        }
    }

    private val copies = mutableSetOf<String>()

    /** 今の中身を [name] として写す。[isWhole] が false なら、共通の表だけ */
    fun save(name: String, isWhole: Boolean) {
        val schema = COPY_PREFIX + name
        keeper.execute("CREATE SCHEMA $schema")
        for (table in if (isWhole) tables else shared) if (names("SELECT 1 FROM $table LIMIT 1").isNotEmpty()) keeper.execute("CREATE UNLOGGED TABLE $schema.$table AS TABLE public.$table")
        keeper.execute("CREATE TABLE $schema.test_sequences AS SELECT sequencename::text AS name, last_value AS value FROM pg_sequences WHERE schemaname = 'public' AND last_value IS NOT NULL")
        keeper.execute("ANALYZE ${shared.joinToString()}")
        copies += name
        loaded = name to changes()
    }

    fun hasSaved(name: String) = name in copies

    /** [name] の写しの状態に戻す。共通の表が変わっていなければ、残して使う */
    fun load(name: String) {
        val schema = COPY_PREFIX + name
        val isKept = hasLoaded(name)
        if (isKept) clearOthers() else truncate(tables).also { ConfirmedRuleStore.clear() }
        val copied = names("SELECT tablename FROM pg_tables WHERE schemaname = '$schema' AND tablename <> 'test_sequences'").filter { !isKept || it !in shared }
        inTransaction {
            // 外部キーの確かめ方は、表が空のときに決まると、全件を順に見るものになる
            keeper.execute("SET LOCAL enable_seqscan = off")
            val parts = copied.mapIndexed { i, table -> columnsOf(table).let { "i$i AS (INSERT INTO $table ($it) OVERRIDING SYSTEM VALUE SELECT $it FROM $schema.$table ORDER BY 1)" } }
            if (parts.isNotEmpty()) keeper.execute("WITH ${parts.joinToString()} SELECT 1")
            keeper.execute("SELECT setval(format('public.%I', name), value) FROM $schema.test_sequences WHERE name IN (${quoted(copied.mapNotNull(sequences::get))})")
        }
        if (!isKept) keeper.execute("ANALYZE ${shared.joinToString()}")
        loaded = name to changes()
    }

    private val columns = mutableMapOf<String, String>()

    /** 計算で決まる列は、写せない */
    private fun columnsOf(table: String) = columns.getOrPut(table) {
        names("SELECT quote_ident(attname) FROM pg_attribute WHERE attrelid = '$table'::regclass AND attnum > 0 AND NOT attisdropped AND attgenerated = '' ORDER BY attnum").joinToString()
    }
}
