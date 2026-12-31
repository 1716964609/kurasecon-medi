package com.sunlightjetrans.kurasecon.medi.common

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.contentType
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respondOutputStream
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.ktor.ext.get
import tools.jackson.module.kotlin.jacksonObjectMapper

/** 使えるファイルの種類（BR-029） */
object FileTypes {
    private val WORD_AND_EXCEL = setOf(
        "application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    )
    private val IMAGES = setOf("jpeg", "png", "gif", "bmp", "tiff", "webp", "heic").map { "image/$it" }
    private val VIDEOS = setOf("mp4", "quicktime", "webm", "mpeg", "x-msvideo").map { "video/$it" }
    /** 音声から記録を作るときの録音（UC-032） */
    private val AUDIOS = setOf("mp4", "mpeg", "webm", "ogg", "wav", "x-wav", "aac", "x-m4a").map { "audio/$it" }
    /** 審査支払機関のファイルの取り込み（UC-071、UC-073）で使う */
    private val DATA = setOf("text/csv", "text/plain")

    fun isForPatient(mimeType: String) = mimeType == "application/pdf" || mimeType in WORD_AND_EXCEL || mimeType in IMAGES || mimeType in VIDEOS
    fun isRecording(mimeType: String) = mimeType in AUDIOS
    fun isAccepted(mimeType: String) = isForPatient(mimeType) || isRecording(mimeType) || mimeType in DATA

    const val DESCRIPTION = "画像、PDF、Word、Excel、動画"
}

private val json = jacksonObjectMapper()

/** ファイルの送受信。送ると場所を表す鍵を返すので、続けて GraphQL の操作に渡す */
fun Route.fileRoutes(application: Application) {
    val storage = application.get<FileStorage>()
    val authenticator = application.get<Authenticator>()

    suspend fun ApplicationCall.answering(operation: String, block: suspend (Actor) -> Unit) {
        val credentials = credentials()
        try {
            val actor = withContext(Dispatchers.IO) {
                requestTransaction({ authenticator.authenticate(credentials.accessToken, credentials.medicalInstitutionId) }) {
                    actor().also { writeOperationLog(it, operation, isSucceeded = true) }
                }
            }
            block(actor)
        } catch (e: BusinessException) {
            val status = when (e.code) {
                ErrorCode.UNAUTHENTICATED -> HttpStatusCode.Unauthorized
                ErrorCode.FORBIDDEN -> HttpStatusCode.Forbidden
                ErrorCode.NOT_FOUND -> HttpStatusCode.NotFound
                else -> HttpStatusCode.BadRequest
            }
            val body = mapOf("code" to e.code.name, "rule" to e.rule, "reasons" to e.reasons)
            respondText(json.writeValueAsString(body), ContentType.Application.Json, status)
        }
    }

    post("/files") {
        call.answering("uploadFile") { actor ->
            val type = call.request.contentType().withoutParameters().toString()
            if (!FileTypes.isAccepted(type)) reject("使える種類は、${FileTypes.DESCRIPTION}です", "BR-029")
            val stored = withContext(Dispatchers.IO) { storage.save(actor.medicalInstitutionId, type, call.receiveChannel().toInputStream()) }
            call.respondText(json.writeValueAsString(stored), ContentType.Application.Json, HttpStatusCode.Created)
        }
    }

    get("/files/{institution}/{id}") {
        call.answering("downloadFile") { actor ->
            val file = storage.find(actor.medicalInstitutionId, "${call.parameters["institution"]}/${call.parameters["id"]}") ?: notFound("ファイル")
            call.response.header("X-Content-Type-Options", "nosniff")
            call.response.header(HttpHeaders.CacheControl, "no-store") // 端末に残さない（NFR-021）
            call.respondOutputStream(ContentType.parse(file.mimeType)) { storage.open(file).use { it.copyTo(this) } }
        }
    }
}
