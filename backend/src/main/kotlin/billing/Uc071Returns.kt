package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.JST
import com.sunlightjetrans.kurasecon.medi.common.get
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.notFound
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import java.security.MessageDigest
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.lessEq

enum class ReturnState {
    未修正, 修正済, 再請求済,

    /** 再請求をせず、保留を解除して新しく請求した（A3） */
    月遅れ請求,
}

data class ReturnedReceiptView(
    @GraphQLDescription("返戻ファイルの中の番号") val receiptNumber: Int,
    val patientName: String, val treatmentMonth: String, val scope: ReturnReasonScope,
    @GraphQLDescription("元のレセプト。見つからなければ空で、再請求ファイルには出力できない") val receipt: Receipt?,
    val patient: Patient?, val state: ReturnState, val reasons: List<ReturnReason>,
)

@GraphQLDescription("返戻ファイルと、患者ごとの返戻の理由")
data class ReturnFileView(val file: ReturnFile, val receipts: List<ReturnedReceiptView>, @GraphQLDescription("画像の資料の送り方（BR-210）") val notice: String)

data class DownloadedReturnFile(val storageKey: String, val fileName: String)

/** 審査支払機関のファイルに書かれた、レセプトの手がかり */
data class ClaimReference(val patientNumber: String?, val treatmentMonth: String, val scope: ReceiptScope, val insurerNumber: String?, val points: Int?)

/** 受理されたレセプト */
object AcceptedReceipts {
    /** 患者番号、診療月、入外の合うものから、保険者番号、点数の順に合うものを選ぶ */
    fun find(references: Collection<ClaimReference>, payer: UkeFilePayer): Map<ClaimReference, Receipt> {
        val patients = PatientTable.list { PatientTable.patientNumber inList references.mapNotNull { it.patientNumber } }.associateBy { it.patientNumber }
        val receipts = ReceiptTable.list { (ReceiptTable.patientId inList patients.values.map { it.id }) and (ReceiptTable.treatmentMonth inList references.map { it.treatmentMonth }.distinct()) }
        val accepted = acceptedOf(receipts, payer)
        val groups = ClaimGroups(accepted.map { it.insuranceCombinationId })
        fun insurerOf(receipt: Receipt) = groups.combinations.getValue(receipt.insuranceCombinationId).patientHealthInsuranceId?.let { groups.insurances.getValue(it).insurerNumber }
        return references.distinct().mapNotNull { reference ->
            val patient = patients[reference.patientNumber] ?: return@mapNotNull null
            accepted.filter { it.patientId == patient.id && it.treatmentMonth == reference.treatmentMonth && it.scope == reference.scope }
                .minWithOrNull(compareBy({ insurerOf(it) != reference.insurerNumber }, { it.totalPoints != reference.points }, { it.id }))?.let { reference to it }
        }.toMap()
    }

    fun acceptedOf(receipts: List<Receipt>, payer: UkeFilePayer): List<Receipt> {
        val files = UkeFileTable.listByIds(receipts.mapNotNull { it.ukeFileId }.toSet()).filterValues { it.status == UkeFileStatus.受理 && it.payer == payer }.keys
        return receipts.filter { it.ukeFileId in files }
    }
}

/** 返戻の取り込みと再請求（UC-071） */
class ReturnFiles(private val storage: FileStorage, private val claimFiles: ClaimFiles, private val online: OnlineClaims) {
    private fun read(key: String) = storage.open(storage.get(key)).use { it.readBytes() }

    fun download(offerId: Long): DownloadedReturnFile {
        val offer = online.returnFiles().find { it.id == offerId } ?: notFound("返戻ファイル")
        return DownloadedReturnFile(storage.save(institutionId(), ClaimFiles.MIME_TYPE, online.download(offerId).inputStream()).key, offer.fileName)
    }

    fun import(storageKey: String): ReturnFile {
        val bytes = read(storageKey)
        serialize("return-files")
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
        ReturnFileTable.list { ReturnFileTable.contentHash eq hash }.firstOrNull()?.let {
            reject("このファイルは、${it.uploadedAt.atZoneSameInstant(JST).format(DATE_TIME)} にアップロード済みです")
        }
        val content = ReturnFileFormat.parse(bytes)
        if (content.institutionCode != claimFiles.requireInstitutionCode().institutionCode) reject("ほかの医療機関の返戻ファイルです")
        // A1
        validate {
            content.claims.groupBy { it.patientNumber ?: (it.patientName to it.birthDate) }.values.filter { it.size > 1 }.forEach { same ->
                val label = same.first().patientNumber?.let { "患者番号 $it" } ?: "レセプト番号 ${same.joinToString("・") { "${it.number}" }}"
                add("$label：同じ患者のレセプトが ${same.size} 件あります。一つのファイルに同じ患者が重複していると、処理できません")
            }
        }
        content.claims.map { "${it.treatmentMonth}" }.distinct().sorted().forEach { serialize("receipts:$it") }
        val originals = originalsOf(content)
        val file = ReturnFileTable.add(
            ReturnFile(0, institutionId(), content.kind, "${content.claims.minOf { it.treatmentMonth }}", content.payer, "${content.processedMonth}", hash, storageKey, AppClock.now()),
        )
        ReturnReasonTable.addAll(
            content.claims.flatMap { claim ->
                claim.reasons.map {
                    ReturnReason(
                        0, file.id, originals[claim]?.id, ReturnReasonScope.valueOf(claim.scope.name), it.text.take(MAX_REASON), false, claim.number, "${claim.treatmentMonth}", claim.patientName, it.code,
                    )
                }
            },
        )
        // 直せるように請求から外し、直し終わるまでほかの請求ファイルに入れない
        originals.values.forEach { ReceiptTable.overwrite(it.copy(status = ReceiptStatus.請求保留, ukeFileId = null)) }
        return file
    }

    /** 受理されたレセプトの中から、患者番号、診療月、入外、保険者番号、点数の順に合うものを選ぶ */
    private fun originalsOf(content: ReturnFileContent): Map<ReturnedClaim, Receipt> {
        val references = content.claims.associateWith { ClaimReference(it.patientNumber, "${it.treatmentMonth}", it.scope, it.insurerNumber, it.points) }
        val found = AcceptedReceipts.find(references.values, UkeFilePayer.valueOf(content.payer.name))
        return references.mapNotNull { (claim, reference) -> found[reference]?.let { claim to it } }.toMap()
    }

    fun view(files: List<ReturnFile>): List<ReturnFileView> {
        val reasons = ReturnReasonTable.list { ReturnReasonTable.returnFileId inList files.map { it.id } }
        val receipts = ReceiptTable.listByIds(reasons.mapNotNull { it.receiptId }.toSet())
        val patients = PatientTable.listByIds(receipts.values.map { it.patientId }.toSet())
        val outputs = UkeFileTable.listByIds(reasons.mapNotNull { it.ukeFileId }.toSet())
        return files.map { file ->
            val claims = reasons.filter { it.returnFileId == file.id }.groupBy { it.receiptNumber }.toSortedMap().values.map { own ->
                val first = own.first()
                val receipt = first.receiptId?.let(receipts::getValue)
                ReturnedReceiptView(first.receiptNumber, first.patientName, first.treatmentMonth, first.scope, receipt, receipt?.let { patients.getValue(it.patientId) }, stateOf(own, receipt, outputs), own.sortedBy { it.id })
            }
            ReturnFileView(file, claims, NOTICE)
        }
    }

    private fun stateOf(reasons: List<ReturnReason>, receipt: Receipt?, outputs: Map<Long, UkeFile>): ReturnState {
        val output = reasons.first().ukeFileId?.let(outputs::getValue)
        return when {
            output != null && (output.status == UkeFileStatus.提出済 || output.status == UkeFileStatus.受理) -> ReturnState.再請求済
            receipt != null && receipt.status !in ReceiptHolds.HELD && (output == null || receipt.ukeFileId != output.id) -> ReturnState.月遅れ請求
            reasons.all { it.isFixed } -> ReturnState.修正済
            else -> ReturnState.未修正
        }
    }

    /** 手順 5。印を外すと、まだ提出していない再請求ファイルからも外す */
    fun mark(reasonId: Long, isFixed: Boolean): ReturnFile {
        val target = ReturnReasonTable.get(reasonId)
        val file = ReturnFileTable.lock(target.returnFileId)
        val claim = view(listOf(file)).single().receipts.single { it.receiptNumber == target.receiptNumber }
        if (claim.state == ReturnState.再請求済) reject("すでに再請求したレセプトです")
        if (claim.state == ReturnState.月遅れ請求) reject("保留を解除して、新しく請求することにしたレセプトです")
        val output = target.ukeFileId
        if (!isFixed && output != null) {
            serialize("receipts:${claim.treatmentMonth}")
            ReturnReasonTable.list { (ReturnReasonTable.returnFileId eq file.id) and (ReturnReasonTable.receiptNumber eq target.receiptNumber) }.forEach { ReturnReasonTable.overwrite(it.copy(ukeFileId = null)) }
            claim.receipt?.let { ReceiptTable.overwrite(ReceiptTable.lock(it.id).copy(status = ReceiptStatus.請求保留, ukeFileId = null)) }
        }
        ReturnReasonTable.save(ReturnReasonTable.lock(reasonId).copy(isFixed = isFixed))
        return file
    }

    /** 手順 6・7：すべての理由が修正済の患者だけを出力する（BR-209） */
    fun output(returnFileId: Long, claimMonth: YearMonth): UkeFile {
        val source = ReturnFileTable.lock(returnFileId)
        if (AppClock.today() > ClaimFiles.deadlineOf(claimMonth)) reject("${claimMonth.year} 年 ${claimMonth.monthValue} 月の請求は締め切りました。後の月を選んでください", "BR-202")
        val ready = view(listOf(source)).single().receipts.filter { it.state == ReturnState.修正済 && it.receipt != null }
        if (ready.isEmpty()) reject("すべての理由が修正済になった患者がいません", "BR-209")
        if (ready.any { YearMonth.parse(it.treatmentMonth) >= claimMonth }) reject("請求年月は、診療月の翌月以降にしてください")
        ready.map { YearMonth.parse(it.treatmentMonth) }.distinct().sorted().forEach { Receipts.sync(it) }
        val receipts = ReceiptTable.getAll(ready.map { it.receipt!!.id })
        val numbers = ready.associate { it.receipt!!.id to it.receiptNumber }
        val payer = UkeFilePayer.valueOf(source.payer.name)
        val groups = ClaimGroups(receipts.map { it.insuranceCombinationId })
        val (targets, moved) = receipts.partition { groups.payerOf(it.insuranceCombinationId) == payer }
        val origins = ReturnFileFormat.parse(read(source.storageKey)).claims.associate { it.number to it.origin }
        val file = UkeFileTable.add(
            UkeFile(0, institutionId(), "$claimMonth", payer, UkeFilePurpose.請求用, UkeFileScope.入外両方, null, ClaimFiles.FILE_NAME, null, UkeFileStatus.作成中, 0, 0, null, null, source.id, AppClock.now()),
        )
        val made = claimFiles.write(file, targets, targets.associate { it.id to origins.getValue(numbers.getValue(it.id)) })
        // A3
        val errors = moved.map { it.patientId to ReceiptProblem(ReceiptProblemKind.記録不可, "審査支払機関が変わっています。再請求をせず、保留を解除して、月遅れで新しく請求してください") }
        val saved = claimFiles.store(file, ClaimFiles.Made(made.content, made.receipts, made.points, made.errors + errors))
        ReceiptTable.getAll(made.receipts.map { it.id }).forEach { ReceiptTable.overwrite(it.copy(status = ReceiptStatus.保留解除, claimMonth = "$claimMonth", ukeFileId = file.id)) }
        val written = made.receipts.map { it.id }.toSet()
        ReturnReasonTable.list { ReturnReasonTable.returnFileId eq source.id }.filter { it.receiptId in written }.forEach { ReturnReasonTable.overwrite(it.copy(ukeFileId = file.id)) }
        return saved
    }

    private companion object {
        const val MAX_REASON = 1000
        const val NOTICE = "画像の資料は、再請求ファイルに添付できません。必要なときは、紙で郵送してください"
        val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    }
}

class ReturnFileQuery(private val returns: ReturnFiles, private val online: OnlineClaims) : Query {
    @GraphQLDescription("UC-071 手順 1：審査支払機関に置いてある返戻ファイル。ダウンロードできるのは 3 か月以内だけ（BR-207）")
    fun availableReturnFiles(): List<ReturnFileOffer> = online.returnFiles().filter { it.downloadableUntil >= AppClock.today() }

    @GraphQLDescription("UC-071：アップロードした返戻ファイル。審査支払機関が返戻した年月で絞る。新しい順")
    fun returnFiles(from: String, to: String): List<ReturnFileView> {
        val (first, last) = parseYearMonth(from).toString() to parseYearMonth(to).toString()
        return returns.view(ReturnFileTable.list { (ReturnFileTable.processedMonth greaterEq first) and (ReturnFileTable.processedMonth lessEq last) }.sortedByDescending { it.id })
    }

    @GraphQLDescription("UC-071 手順 2：返戻ファイルの、患者ごとの理由と状態")
    fun returnFile(id: Long): ReturnFileView = returns.view(listOf(ReturnFileTable.get(id))).single()
}

class ReturnFileMutation(private val returns: ReturnFiles, private val claimFiles: ClaimFiles) : Mutation {
    private fun view(file: ReturnFile) = returns.view(listOf(file)).single()

    @GraphQLDescription("UC-071 手順 1：オンライン請求システム（シミュレーター）から返戻ファイルをダウンロードする。中身は GET /files/{storageKey} で受け取る")
    fun downloadReturnFile(id: Long): DownloadedReturnFile = returns.download(id)

    @GraphQLDescription("UC-071 手順 1・2：POST /files でアップロードした返戻ファイルを取り込む。元のレセプトは「請求保留」になる")
    fun importReturnFile(storageKey: String): ReturnFileView = view(returns.import(storageKey))

    @GraphQLDescription("UC-071 手順 5：理由に、修正済の印を付ける。isFixed を false にすると外す")
    fun markReturnReason(id: Long, isFixed: Boolean = true): ReturnFileView = view(returns.mark(id, isFixed))

    @GraphQLDescription("UC-071 手順 6・7：すべての理由が修正済の患者だけの再請求ファイルを作る（BR-209）。提出の印は submitClaimFile で付ける")
    fun createReclaimFile(returnFileId: Long, claimMonth: String): ClaimFileView = claimFiles.view(listOf(returns.output(returnFileId, parseYearMonth(claimMonth)))).single()
}
