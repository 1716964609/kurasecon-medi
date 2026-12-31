package com.sunlightjetrans.kurasecon.medi.common

import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

/** ファイルの置き場所。本番では S3 を使う（C-003 により、いまはアプリの中の代わりの実装で動かす） */
interface FileStorage {
    /** 大きすぎるときは何も残さずに断る */
    fun save(medicalInstitutionId: Long, mimeType: String, content: InputStream): StoredFile

    /** ほかの医療機関のファイルは、存在しないものとして扱う */
    fun find(medicalInstitutionId: Long, key: String): StoredFile?
    fun open(file: StoredFile): InputStream

    /** すでになければ何もしない */
    fun delete(file: StoredFile)
}

data class StoredFile(val key: String, val mimeType: String, val size: Long)

fun FileStorage.saveText(content: String, mimeType: String, charset: java.nio.charset.Charset = Charsets.UTF_8): StoredFile =
    save(institutionId(), mimeType, content.toByteArray(charset).inputStream())

fun FileStorage.get(key: String): StoredFile = find(institutionId(), key) ?: notFound("ファイル")

/** S3 の代わりに、このコンピューターのフォルダに置く */
class LocalFileStorage(private val directory: Path, private val maxBytes: Long) : FileStorage {
    override fun save(medicalInstitutionId: Long, mimeType: String, content: InputStream): StoredFile {
        val key = "$medicalInstitutionId/${UUID.randomUUID()}"
        val path = directory.resolve(key)
        Files.createDirectories(path.parent)
        var size = 0L
        try {
            Files.newOutputStream(path).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = content.read(buffer)
                    if (read < 0) break
                    size += read
                    if (size > maxBytes) reject("ファイルが大きすぎます。1 ファイルの最大は ${maxBytes / GIGABYTE} GB です", "BR-029")
                    out.write(buffer, 0, read)
                }
            }
        } catch (e: Exception) {
            Files.deleteIfExists(path)
            throw e
        }
        Files.writeString(typeOf(path), mimeType)
        return StoredFile(key, mimeType, size)
    }

    override fun find(medicalInstitutionId: Long, key: String): StoredFile? {
        if (!KEY.matches(key) || key.substringBefore('/') != medicalInstitutionId.toString()) return null
        val path = directory.resolve(key)
        if (!Files.exists(path)) return null
        return StoredFile(key, Files.readString(typeOf(path)), Files.size(path))
    }

    override fun open(file: StoredFile): InputStream = Files.newInputStream(directory.resolve(file.key))

    override fun delete(file: StoredFile) {
        val path = directory.resolve(file.key)
        Files.deleteIfExists(path)
        Files.deleteIfExists(typeOf(path))
    }

    private fun typeOf(path: Path) = path.resolveSibling("${path.fileName}.type")

    private companion object {
        const val GIGABYTE = 1024L * 1024 * 1024
        val KEY = Regex("[0-9]+/[0-9a-f-]{36}")
    }
}
