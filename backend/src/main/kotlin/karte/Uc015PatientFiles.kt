package com.sunlightjetrans.henrypoc.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.AppClock
import com.sunlightjetrans.henrypoc.common.FileStorage
import com.sunlightjetrans.henrypoc.common.FileTypes
import com.sunlightjetrans.henrypoc.common.get
import com.sunlightjetrans.henrypoc.common.reject
import org.jetbrains.exposed.v1.core.eq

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

    @GraphQLDescription("UC-015：タイトル、備考、フォルダを変える")
    fun updatePatientFile(id: Long, input: PatientFileInput): PatientFile {
        val file = PatientFileTable.lock(id)
        check(input)
        return PatientFileTable.save(file.copy(title = input.title, memo = input.memo, patientFileFolderId = input.patientFileFolderId))
    }

    private fun check(input: PatientFileInput) {
        if (input.title.isBlank()) reject("タイトルを入力してください")
        input.patientFileFolderId?.let(PatientFileFolderTable::get)
    }
}
