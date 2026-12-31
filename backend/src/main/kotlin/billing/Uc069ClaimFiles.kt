package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.BusinessException
import com.sunlightjetrans.kurasecon.medi.common.FileStorage
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.get
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.institutionTransaction
import com.sunlightjetrans.kurasecon.medi.common.parseYearMonth
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.serialize
import com.sunlightjetrans.kurasecon.medi.karte.MedicalInstitutionTable
import com.sunlightjetrans.kurasecon.medi.karte.Patient
import com.sunlightjetrans.kurasecon.medi.karte.PatientRules
import com.sunlightjetrans.kurasecon.medi.karte.PatientTable
import java.time.LocalDate
import java.time.YearMonth
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.slf4j.LoggerFactory

data class ClaimFileProblem(val error: UkeGenerationError, val patient: Patient?, @GraphQLDescription("このために、患者のレセプトをファイルに入れなかったか") val isExcluded: Boolean)

@GraphQLDescription("請求ファイルと、作成のときに見つかった問題。ファイルは、GET /files/{storageKey} でダウンロードする")
data class ClaimFileView(
    val file: UkeFile,
    @GraphQLDescription("提出の締切。週末や年末でも延びない（BR-202）") val deadline: LocalDate,
    val problems: List<ClaimFileProblem>,
)

/** 請求ファイルの作成と提出（UC-069）。作成はキューに入れて裏側で行う（NFR-008） */
class ClaimFiles(private val storage: FileStorage, private val online: OnlineClaims) {
    private val log = LoggerFactory.getLogger(ClaimFiles::class.java)

    fun start(claimMonth: YearMonth, payer: UkeFilePayer, purpose: UkeFilePurpose, scope: UkeFileScope): UkeFile {
        if (payer == UkeFilePayer.労災) reject("労災の請求ファイルは、労災請求の画面で作成してください")
        requireInstitutionCode()
        requireIdle()
        val file = UkeFileTable.add(UkeFile(0, institutionId(), claimMonth.toString(), payer, purpose, scope, null, FILE_NAME, null, UkeFileStatus.作成中, 0, 0, null, null, null, AppClock.now()))
        enqueue(Topic.請求ファイル作成, file.id)
        return file
    }

    /** UC-072 手順 3：労働基準監督署ごとのファイル */
    fun startAccident(claimMonth: YearMonth, scope: UkeFileScope): List<UkeFile> {
        val institution = requireInstitutionCode()
        requireIdle()
        return AccidentClaimFiles.start(claimMonth, scope, institution)
    }

    private fun requireIdle() {
        serialize("claim-files")
        if (UkeFileTable.exists { UkeFileTable.status eq UkeFileStatus.作成中 }) reject("ほかの職員が請求ファイルを作成しています。しばらくしてから、やり直してください")
    }

    /** 記録条件仕様では、都道府県 2 桁、点数表 1 桁、医療機関コード 7 桁に分けて書く */
    fun requireInstitutionCode() = MedicalInstitutionTable.get(institutionId()).also {
        if (!it.institutionCode.matches(INSTITUTION_CODE)) reject("医療機関番号を、都道府県、点数表、医療機関コードの順の 10 桁の数字で登録してください")
    }

    class Made(val content: ByteArray?, val receipts: List<Receipt>, val points: Long, val errors: List<Pair<Long?, ReceiptProblem>>)

    /** 裏側の処理。失敗しても「作成中」のまま残さず、次の作成を妨げない */
    fun make(fileId: Long) {
        val file = UkeFileTable.lock(fileId)
        if (file.status != UkeFileStatus.作成中) return
        val result = runCatching { institutionTransaction(file.medicalInstitutionId) { build(file) } }
        val made = result.getOrElse { error ->
            if (error !is BusinessException) log.warn("請求ファイルの作成に失敗した：file={}, 種類={}", fileId, error.javaClass.simpleName)
            UkeFileTable.overwrite(file.copy(status = UkeFileStatus.失敗, resultMessage = (error as? BusinessException)?.reasons?.joinToString("／")?.take(MAX_RESULT) ?: "システムの中で問題が起きました。やり直してください"))
            return
        }
        store(file, made)
        // 労災では、作り始めるときに選んだレセプトのうち、外したものの印を消す
        if (file.payer == UkeFilePayer.労災) {
            val written = made.receipts.map { it.id }.toSet()
            ReceiptTable.list { ReceiptTable.ukeFileId eq fileId }.filter { it.id !in written }.forEach { ReceiptTable.overwrite(it.copy(ukeFileId = null)) }
        }
        if (file.purpose == UkeFilePurpose.請求用) ReceiptTable.getAll(made.receipts.map { it.id }).forEach { ReceiptTable.overwrite(it.copy(ukeFileId = fileId)) }
    }

    /** 作った内容と、見つかった問題を保存する */
    fun store(file: UkeFile, made: Made): UkeFile {
        UkeGenerationErrorTable.addAll(made.errors.map { (patientId, problem) -> UkeGenerationError(0, file.id, patientId, kindOf(problem.kind), problem.message.take(MAX_ERROR)) })
        val saved = if (made.content == null) {
            file.copy(status = UkeFileStatus.失敗, resultMessage = "ファイルに入れられるレセプトがありません")
        } else {
            val stored = storage.save(file.medicalInstitutionId, MIME_TYPE, made.content.inputStream())
            file.copy(status = UkeFileStatus.作成済, storageKey = stored.key, receiptCount = made.receipts.size, totalPoints = made.points, generatedAt = AppClock.now())
        }
        UkeFileTable.overwrite(saved)
        return saved
    }

    /** 知らせるだけの、UKE にない問題は記録しない */
    private fun kindOf(kind: ReceiptProblemKind) = UkeGenerationErrorKind.valueOf(kind.name)

    private fun build(file: UkeFile): Made {
        val claimMonth = YearMonth.parse(file.claimMonth)
        if (file.payer == UkeFilePayer.労災) return write(file, ordered(ReceiptTable.list { ReceiptTable.ukeFileId eq file.id }), emptyMap())
        val made = write(file, targetsOf(claimMonth, file.payer, file.scope), emptyMap())
        val withoutReceipt = ReceiptChecks.withoutReceipt(claimMonth.minusMonths(1), Receipts.ofClaimMonth(claimMonth)).filter { it.scope in scopesOf(file.scope) }
        val others = PatientTable.listByIds(withoutReceipt.map { it.patientId }.toSet())
        return Made(made.content, made.receipts, made.points, made.errors + withoutReceipt.filterNot { PatientRules.isExcludedFromClaim(others.getValue(it.patientId)) }.map { it.patientId to it.problem })
    }

    /** レセプトを点検し、問題のないものを書く。再請求では、元の返戻の内容を [origins] で渡す */
    fun write(file: UkeFile, targets: List<Receipt>, origins: Map<Long, ReturnedOrigin>): Made {
        val problems = ReceiptChecks.of(targets).mapValues { (_, found) -> found.filter { it.kind in RECORDED } }
        val errors = targets.flatMap { receipt -> problems.getValue(receipt.id).map<ReceiptProblem, Pair<Long?, ReceiptProblem>> { receipt.patientId to it } }.toMutableList()
        val isForClaim = file.purpose == UkeFilePurpose.請求用
        val institution = requireInstitutionCode()
        if (targets.isEmpty()) return Made(null, emptyList(), 0, errors)
        val writer: ClaimWriter = if (file.payer == UkeFilePayer.労災) AccidentClaimFiles.writerOf(targets, institution) else UkeWriter(institution, YearMonth.parse(file.claimMonth), file.payer)
        val written = mutableListOf<Receipt>()
        // 点検用は、直す前の内容を確かめるためのものなので、問題のあるレセプトも入れる
        for (chunk in targets.filter { receipt -> !isForClaim || problems.getValue(receipt.id).none { it.blocksClaim } }.chunked(CHUNK)) {
            val contents = ReceiptContents.of(chunk).associateBy { it.receipt.id }
            val details = ClaimDetails.of(contents.values.toList())
            for (receipt in chunk) {
                try {
                    writer.add(contents.getValue(receipt.id), details.getValue(receipt.id), if (isForClaim) emptyList() else ReceiptContents.outsidePrescriptionsOf(receipt), origins[receipt.id])
                    written += receipt
                } catch (e: UnwritableReceipt) {
                    errors += receipt.patientId to ReceiptProblem(ReceiptProblemKind.記録不可, e.message!!)
                }
            }
        }
        return Made(if (written.isEmpty()) null else writer.finish(), written, written.sumOf { it.totalPoints.toLong() }, errors)
    }

    /** 手順 4：職員が、ダウンロードしたファイルをオンライン請求システムに出す */
    fun submit(fileId: Long): UkeFile {
        val file = UkeFileTable.lock(fileId)
        if (file.purpose == UkeFilePurpose.点検用) reject("点検用のファイルは、請求に使えません", "BR-197")
        if (file.status != UkeFileStatus.作成済) reject("作成済みで、まだ提出していないファイルだけを提出できます")
        val month = YearMonth.parse(file.claimMonth)
        if (AppClock.today() > deadlineOf(month)) reject("${month.monthValue} 月分の請求は、${deadlineOf(month)} で締め切りました。翌月の請求にしてください", "BR-202")
        if (AppClock.today() < month.atDay(1)) reject("診療月が終わってから提出してください")
        val receipts = ReceiptTable.list { ReceiptTable.ukeFileId eq fileId }
        receipts.map { YearMonth.parse(it.treatmentMonth) }.distinct().sorted().forEach { Receipts.sync(it) }
        val current = ReceiptTable.list { ReceiptTable.ukeFileId eq fileId }
        val isChanged = current.size != file.receiptCount || current.sumOf { it.totalPoints.toLong() } != file.totalPoints || current.any { it.status in ReceiptHolds.HELD }
        if (isChanged) reject("ファイルを作成した後に、会計、保留、または新しいファイルの作成で、内容が変わっています。作り直してください")
        // UC-071 手順 8：返戻の再請求なら、返戻ファイルにも提出した日時を残す
        file.returnFileId?.let { ReturnFileTable.save(ReturnFileTable.lock(it).copy(submittedAt = AppClock.now())) }
        return UkeFileTable.save(file.copy(status = UkeFileStatus.提出済, submittedAt = AppClock.now()))
    }

    /** 手順 5・6。エラーがあれば差し戻され、直して作り直す（A3） */
    fun confirm(fileId: Long): UkeFile {
        val file = UkeFileTable.lock(fileId)
        if (file.status != UkeFileStatus.提出済) reject("提出して、結果を待っているファイルではありません")
        val errors = online.examine(storage.open(storage.get(file.storageKey!!)).use { it.readBytes() })
        if (errors.isNotEmpty()) return UkeFileTable.save(file.copy(status = UkeFileStatus.差戻し, resultMessage = errors.joinToString("／").take(MAX_RESULT)))
        ReceiptTable.list { ReceiptTable.ukeFileId eq fileId }.forEach { ReceiptTable.overwrite(it.copy(claimMonth = file.claimMonth)) }
        return UkeFileTable.save(file.copy(status = UkeFileStatus.受理, resultMessage = "${file.receiptCount} 件を受理しました"))
    }

    fun view(files: List<UkeFile>): List<ClaimFileView> {
        val errors = UkeGenerationErrorTable.list { UkeGenerationErrorTable.ukeFileId inList files.map { it.id } }.sortedBy { it.id }
        val patients = PatientTable.listByIds(errors.mapNotNull { it.patientId }.toSet())
        return files.map { file ->
            val own = errors.filter { it.ukeFileId == file.id }.map { ClaimFileProblem(it, it.patientId?.let(patients::getValue), file.purpose == UkeFilePurpose.請求用 && ReceiptProblemKind.valueOf(it.kind.name).blocks) }
            ClaimFileView(file, deadlineOf(YearMonth.parse(file.claimMonth)), own)
        }
    }

    companion object {
        const val FILE_NAME = "RECEIPTC.UKE"
        const val MIME_TYPE = "application/octet-stream"
        private const val DEADLINE_DAY = 10
        private const val CHUNK = 200
        private const val MAX_RESULT = 1000
        private const val MAX_ERROR = 500

        /** 締切の日。週末や年末でも延びない（BR-202） */
        fun deadlineOf(claimMonth: YearMonth): LocalDate = claimMonth.atDay(DEADLINE_DAY)

        private fun scopesOf(scope: UkeFileScope): List<ReceiptScope> = when (scope) {
            UkeFileScope.入外両方 -> ReceiptScope.entries
            UkeFileScope.入院のみ -> listOf(ReceiptScope.入院)
            UkeFileScope.外来のみ -> listOf(ReceiptScope.外来)
        }

        /** 請求月の、これから請求するレセプト。会計の今の内容に合わせてから選ぶ */
        fun targetsOf(claimMonth: YearMonth, payer: UkeFilePayer, scope: UkeFileScope): List<Receipt> {
            (Receipts.ofClaimMonth(claimMonth).map { YearMonth.parse(it.treatmentMonth) } + claimMonth.minusMonths(1)).distinct().sorted().forEach { Receipts.sync(it) }
            val all = Receipts.ofClaimMonth(claimMonth)
            val patients = PatientTable.listByIds(all.map { it.patientId }.toSet())
            val groups = ClaimGroups(all.map { it.insuranceCombinationId })
            // BR-205：テスト患者は、請求ファイルに入れない
            return (all - Receipts.submittedOf(all).toSet() - Receipts.reclaimedOf(all).toSet())
                .filter { it.scope in scopesOf(scope) && it.status !in ReceiptHolds.HELD && groups.payerOf(it.insuranceCombinationId) == payer && !PatientRules.isExcludedFromClaim(patients.getValue(it.patientId)) }.let { ordered(it, patients) }
        }

        private fun ordered(receipts: List<Receipt>, patients: Map<Long, Patient> = PatientTable.listByIds(receipts.map { it.patientId }.toSet())) =
            receipts.sortedWith(compareBy({ patients.getValue(it.patientId).patientNumber }, { it.scope }, { it.treatmentMonth }, { it.periodStart }))

        private val INSTITUTION_CODE = Regex("[0-9]{10}")
        private val RECORDED = ReceiptProblemKind.entries.filter { kind -> UkeGenerationErrorKind.entries.any { it.name == kind.name } }.toSet()
    }
}

class ClaimFileQuery(private val files: ClaimFiles) : Query {
    @GraphQLDescription("UC-069：請求年月の請求ファイル。新しい順")
    fun claimFiles(claimMonth: String): List<ClaimFileView> {
        val month = parseYearMonth(claimMonth).toString()
        return files.view(UkeFileTable.list { UkeFileTable.claimMonth eq month }.sortedByDescending { it.id })
    }

    @GraphQLDescription("UC-069 手順 3・A2：請求ファイルの作成の状態と、患者ごとのエラー")
    fun claimFile(id: Long): ClaimFileView = files.view(listOf(UkeFileTable.get(id))).single()
}

class ClaimFileMutation(private val files: ClaimFiles) : Mutation {
    private fun view(file: UkeFile) = files.view(listOf(file)).single()

    @GraphQLDescription("UC-069 手順 1～3：請求ファイルを、裏側で作り始める。進み具合は claimFile で見る。エラーのあるレセプトは入れずに、一覧にする（A2）")
    fun startClaimFile(claimMonth: String, payer: UkeFilePayer, purpose: UkeFilePurpose, scope: UkeFileScope = UkeFileScope.入外両方): ClaimFileView = view(files.start(parseYearMonth(claimMonth), payer, purpose, scope))

    @GraphQLDescription("UC-069 手順 4：請求ファイルを、オンライン請求システム（シミュレーター）に提出する")
    fun submitClaimFile(id: Long): ClaimFileView = view(files.submit(id))

    @GraphQLDescription("UC-069 手順 5・6：受理の検査の結果を確認する。エラーがあれば「差戻し」になる（A3）")
    fun confirmClaimFile(id: Long): ClaimFileView = view(files.confirm(id))
}
