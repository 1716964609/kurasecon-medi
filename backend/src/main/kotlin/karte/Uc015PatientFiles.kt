package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.FileTypes
import com.sunlightjetrans.kurasecon.medi.common.afterCommit
import com.sunlightjetrans.kurasecon.medi.common.get
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.reject
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException

data class PatientFileInput(
    val title: String,
    val memo: String? = null,
    @GraphQLDescription("フォルダ。全患者で共通（BR-028）") val patientFileFolderId: Long? = null,
)

class PatientFileQuery : Query {
    @GraphQLDescription("UC-015：患者のファイル。中身は GET /files/{storageKey} で開く")
    fun patientFiles(patientId: Long, patientFileFolderId: Long? = null): List<PatientFile> {
        PatientTable.get(patientId)
        return PatientFileTable.list { PatientFileTable.patientId eq patientId }
            .filter { patientFileFolderId == null || it.patientFileFolderId == patientFileFolderId }.sortedByDescending { it.uploadedAt }
    }
}

class PatientFileMutation(private val storage: FileStorage) : Mutation {
    @GraphQLDescription("UC-015：POST /files で送ったファイルを、患者のファイルとして保存する")
    fun savePatientFile(patientId: Long, storageKey: String, input: PatientFileInput): PatientFile {
        PatientTable.get(patientId)
        val file = storage.get(storageKey)
        if (!FileTypes.isForPatient(file.mimeType)) reject("使える種類は、${FileTypes.DESCRIPTION}です", "BR-029")
        if (PatientFileTable.list { PatientFileTable.storageKey eq storageKey }.isNotEmpty()) reject("このファイルは、すでに保存されています")
        check(input)
        return PatientFileTable.add(
            PatientFile(0, patientId, input.patientFileFolderId, input.title, input.memo, file.mimeType, file.key, AppClock.now()),
        )
    }

    @GraphQLDescription("UC-015 A2：タイトル、備考、フォルダを変える")
    fun updatePatientFile(id: Long, input: PatientFileInput): PatientFile {
        val file = PatientFileTable.lock(id)
        check(input)
        return PatientFileTable.save(file.copy(title = input.title, memo = input.memo, patientFileFolderId = input.patientFileFolderId))
    }

    /** 同意書として使う表は後ろのモジュールにあるので、外部キーで見つける（C-002） */
    @GraphQLDescription("UC-015 A3：ファイルを 1 件削除する。元に戻せないので、確かめてから acceptsWarnings を付けて送り直す（BR-234）")
    fun deletePatientFile(id: Long, acceptsWarnings: Boolean = false): Boolean {
        val file = PatientFileTable.lock(id)
        try {
            PatientFileTable.remove(id)
        } catch (e: ExposedSQLException) {
            if (e.sqlState != FOREIGN_KEY_VIOLATION) throw e
            reject("同意書または診断書として使っているファイルは削除できません", "BR-234")
        }
        if (!acceptsWarnings) reject("削除したファイルは元に戻せません。削除してよいか確かめてください", "BR-234", ErrorCode.NEEDS_CONFIRMATION)
        val stored = storage.find(institutionId(), file.storageKey)
        if (stored != null) afterCommit { storage.delete(stored) }
        return true
    }

    private fun check(input: PatientFileInput) {
        if (input.title.isBlank()) reject("タイトルを入力してください")
        input.patientFileFolderId?.let(PatientFileFolderTable::get)
    }

    private companion object {
        const val FOREIGN_KEY_VIOLATION = "23503"
    }
}
