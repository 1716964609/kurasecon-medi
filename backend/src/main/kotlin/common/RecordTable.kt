package com.sunlightjetrans.kurasecon.medi.common

import java.time.LocalDate
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.Expression
import org.jetbrains.exposed.v1.core.LikePattern
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update

/** 1 行を一つのデータクラスとして読み書きする表 */
abstract class RecordTable<R : Any>(tableName: String, val recordLabel: String) : Table(tableName) {
    val id = long("id").autoIncrement()
    override val primaryKey = PrimaryKey(id)

    abstract fun idOf(record: R): Long
    abstract fun read(row: ResultRow): R
    abstract fun write(to: UpdateBuilder<*>, record: R)

    /** 追加し、番号の付いた行を返す */
    fun add(record: R): R {
        val newId = insert { write(it, record) }[id]
        return get(newId)
    }

    /** たくさんの行をまとめて追加する */
    fun addAll(records: List<R>) {
        batchInsert(records, shouldReturnGeneratedValues = false) { write(this, it) }
    }

    /** まとめて追加し、番号の付いた行を、渡した順に返す */
    fun addEach(records: List<R>): List<R> = if (records.isEmpty()) emptyList() else getAll(batchInsert(records) { write(this, it) }.map { it[id] })

    fun save(record: R): R {
        overwrite(record)
        return get(idOf(record))
    }

    /** 保存した後の行を読み直さない。たくさんの行を続けて直すときに使う */
    fun overwrite(record: R) {
        val updated = update({ id eq idOf(record) }) { write(it, record) }
        if (updated == 0) notFound(recordLabel)
    }

    /** ほかの医療機関の行は RLS で見えないので、存在しないものと同じ扱いになる */
    fun find(recordId: Long): R? = selectAll().where { id eq recordId }.singleOrNull()?.let(::read)

    fun get(recordId: Long): R = find(recordId) ?: notFound(recordLabel)

    /** 状態を変える前に、同時に行われる変更を待たせる */
    fun lock(recordId: Long): R =
        selectAll().where { id eq recordId }.forUpdate().singleOrNull()?.let(::read) ?: notFound(recordLabel)

    fun list(where: () -> Op<Boolean>): List<R> =
        selectAll().where(where()).orderBy(id, SortOrder.ASC).map(::read)

    /** 最大で [limit] 件。患者のように増え続ける表の一覧で使う */
    fun list(limit: Int, where: () -> Op<Boolean>): List<R> =
        selectAll().where(where()).orderBy(id, SortOrder.ASC).limit(limit).map(::read)

    /** [by] の新しい順に、最大で [limit] 件 */
    fun newest(by: Expression<*>, limit: Int, where: () -> Op<Boolean>): List<R> =
        selectAll().where(where()).orderBy(by to SortOrder.DESC, id to SortOrder.DESC).limit(limit).map(::read)

    fun exists(where: () -> Op<Boolean>): Boolean = !select(id).where(where()).limit(1).empty()

    /** 件数が少なく、増え続けない表だけで使う（NFR-005） */
    fun listAll(): List<R> = selectAll().orderBy(id, SortOrder.ASC).map(::read)

    /** 一つでも見つからなければ断る。渡した順に返す */
    fun getAll(ids: List<Long>): List<R> = listByIds(ids).let { found -> ids.map { found[it] ?: notFound(recordLabel) } }

    fun listByIds(ids: Collection<Long>): Map<Long, R> =
        if (ids.isEmpty()) emptyMap() else list { id inList ids.toSet() }.associateBy(::idOf)

    fun remove(recordId: Long) {
        val removed = deleteWhere { id eq recordId }
        if (removed == 0) notFound(recordLabel)
    }

    /** まとめて消す。一つでも見つからなければ断る */
    fun removeAll(recordIds: Collection<Long>) {
        val ids = recordIds.toSet()
        if (ids.isNotEmpty() && deleteWhere { id inList ids } < ids.size) notFound(recordLabel)
    }
}

/** SQL の条件：その日が、終了日を含む期間の中にある */
fun isValidOn(from: Column<LocalDate>, to: Column<LocalDate?>, date: LocalDate): Op<Boolean> = (from lessEq date) and (to.isNull() or (to greaterEq date))

@JvmName("isValidOnOptional")
fun isValidOn(from: Column<LocalDate?>, to: Column<LocalDate?>, date: LocalDate): Op<Boolean> =
    (from.isNull() or (from lessEq date)) and (to.isNull() or (to greaterEq date))

/** SQL の条件：その日か、その日より後に有効な日がある */
fun isValidAfter(to: Column<LocalDate?>, date: LocalDate): Op<Boolean> = to.isNull() or (to greaterEq date)

/** SQL の条件：文字を含む。% と _ も、ただの文字として探す */
infix fun Column<out String?>.contains(word: String): Op<Boolean> = like(LikePattern("%" + LikePattern.ofLiteral(word).pattern + "%", '\\'))
