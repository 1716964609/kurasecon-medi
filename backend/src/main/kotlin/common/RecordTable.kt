package com.sunlightjetrans.henrypoc.common

import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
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

    fun save(record: R): R {
        val updated = update({ id eq idOf(record) }) { write(it, record) }
        if (updated == 0) notFound(recordLabel)
        return get(idOf(record))
    }

    /** ほかの医療機関の行は RLS で見えないので、存在しないものと同じ扱いになる */
    fun find(recordId: Long): R? = selectAll().where { id eq recordId }.singleOrNull()?.let(::read)

    fun get(recordId: Long): R = find(recordId) ?: notFound(recordLabel)

    /** 状態を変える前に、同時に行われる変更を待たせる */
    fun lock(recordId: Long): R =
        selectAll().where { id eq recordId }.forUpdate().singleOrNull()?.let(::read) ?: notFound(recordLabel)

    fun list(where: () -> Op<Boolean>): List<R> =
        selectAll().where(where()).orderBy(id, SortOrder.ASC).map(::read)

    fun listAll(): List<R> = selectAll().orderBy(id, SortOrder.ASC).map(::read)

    fun listByIds(ids: Collection<Long>): Map<Long, R> =
        if (ids.isEmpty()) emptyMap() else list { id inList ids.toSet() }.associateBy(::idOf)

    fun remove(recordId: Long) {
        val removed = deleteWhere { id eq recordId }
        if (removed == 0) notFound(recordLabel)
    }
}
