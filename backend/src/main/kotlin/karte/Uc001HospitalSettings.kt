package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.ErrorCode
import com.sunlightjetrans.kurasecon.medi.common.Period
import com.sunlightjetrans.kurasecon.medi.common.PublicOperation
import com.sunlightjetrans.kurasecon.medi.common.Topic
import com.sunlightjetrans.kurasecon.medi.common.actor
import com.sunlightjetrans.kurasecon.medi.common.enqueue
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.notFound
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.common.requirePermission
import com.sunlightjetrans.kurasecon.medi.common.validate
import com.sunlightjetrans.kurasecon.medi.common.withInstitution
import java.math.BigDecimal
import java.security.MessageDigest
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager

data class MedicalInstitutionInput(
    val institutionCode: String,
    val name: String,
    val address: String,
    val phoneNumber: String,
    val accidentInsuranceCode: String? = null,
    val isTaxExempt: Boolean,
    val taxExemptFrom: LocalDate? = null,
    val administratorName: String? = null,
    @GraphQLDescription("リフィル処方を使うか（UC-034 BR-084）") val isRefillEnabled: Boolean = false,
    @GraphQLDescription("予定時刻から何分過ぎた投与に、予定超過の印を付けるか（UC-049 BR-126）。空なら、日が過ぎたものだけに付ける") val overdueAfterMinutes: Int? = null,
    @GraphQLDescription("直近 1 年間の救急搬送の受入件数。入院しなかった場合を含む（UC-054 BR-139）") val annualAmbulanceCount: Int? = null,
    @GraphQLDescription("外来の会計で最初に印刷する帳票（UC-061）") val outpatientDocuments: List<OutpatientDocumentKind> = OutpatientDocumentKind.entries,
    @GraphQLDescription("0 円の入院の請求書を印刷しないか（UC-066 BR-191）") val skipsZeroInvoice: Boolean = false,
    @GraphQLDescription("算定ナビを使い始める日。空なら使わない。日を消すと、すぐに止まる（UC-095 A3、NFR-056）") val hintStartedOn: LocalDate? = null,
)

@GraphQLDescription("外来の会計で患者に渡す帳票")
enum class OutpatientDocumentKind { 領収書, 明細書, 処方箋, 薬剤情報, お薬手帳のシール }

private const val DOCUMENT_SEPARATOR = "、"
val MedicalInstitution.outpatientDocumentKinds get() = outpatientDocuments.split(DOCUMENT_SEPARATOR).filter { it.isNotEmpty() }.map(OutpatientDocumentKind::valueOf)

data class WardInput(
    val name: String,
    val wardType: WardWardType,
    val isCommunityCare: Boolean,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
    @GraphQLDescription("DPC の対象病棟かどうか") val isDpc: Boolean = false,
)

data class RoomInput(
    val name: String,
    val bedCount: Int,
    @GraphQLDescription("一人あたりの面積（㎡）。差額ベッドにする病室では必要（UC-057 BR-146）") val areaPerBed: BigDecimal? = null,
    val roomCharge: BigDecimal? = null,
    val memo: String? = null,
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
)

data class WardWithRooms(val ward: Ward, val rooms: List<Room>)
data class HospitalSettings(val medicalInstitution: MedicalInstitution, val wards: List<WardWithRooms>)

val Ward.period get() = Period(validFrom, validTo)
val Room.period get() = Period(validFrom, validTo)

/** 同じ病棟、同じ病室の版をまとめる番号。最初の版の番号（BR-277） */
val Ward.placeId get() = firstVersionId ?: id
val Room.placeId get() = firstVersionId ?: id

/** 許可病床数の代わりに使う、その日に有効な病棟の病床数の合計（BR-433） */
class LicensedBeds {
    private val wards = WardTable.listAll().associateBy { it.id }
    private val rooms = RoomTable.listAll()

    fun countOn(date: LocalDate): Int = rooms.filter { date in it.period && date in wards.getValue(it.wardId).period }.sumOf { it.bedCount }

    /** 一般病床の数。療養病棟と精神病棟のほかを、一般病床とみなす（BR-495） */
    fun generalOn(date: LocalDate): Int = rooms.filter { date in it.period && date in wards.getValue(it.wardId).period && wards.getValue(it.wardId).wardType !in OTHER_BEDS }.sumOf { it.bedCount }

    private companion object {
        val OTHER_BEDS = setOf(WardWardType.療養, WardWardType.精神)
    }
}

/** 病棟と病室。内容を変えるときは上書きせず、適用日から新しい 1 件を作る（NFR-035） */
object WardCatalog {
    fun wards(): List<Ward> = WardTable.listAll()

    /** BR-001：有効期間内の病棟と病室だけを使う */
    fun requireUsable(wardId: Long, roomId: Long?, on: LocalDate) {
        val ward = WardTable.get(wardId)
        if (on !in ward.period) reject("病棟が有効期間外です", "BR-001")
        if (roomId == null) return
        val room = RoomTable.get(roomId)
        if (room.wardId != ward.id) reject("病室が、選んだ病棟のものではありません")
        if (on !in room.period) reject("病室が有効期間外です", "BR-001")
    }

    fun wardOn(wardId: Long, on: LocalDate): Ward = PlaceVersions.of(listOf(wardId), emptyList()).wardOn(WardTable.get(wardId).id, on)
    fun roomOn(roomId: Long, on: LocalDate): Room = PlaceVersions.of(emptyList(), listOf(RoomTable.get(roomId).id)).roomOn(roomId, on)

    /** 同じ病棟の、すべての版の番号。病棟の番号で絞るときに使う */
    fun sameWardIds(wardId: Long): Set<Long> = WardCensus.sameWards(WardTable.get(wardId)).map { it.id }.toSet()

    /** 同じ病室の、すべての版の番号 */
    fun sameRoomIds(roomId: Long): Set<Long> = RoomTable.get(roomId).let { room ->
        RoomTable.list { (RoomTable.id eq room.placeId) or (RoomTable.firstVersionId eq room.placeId) }.map { it.id }.toSet()
    }
}

/**
 * 病棟と病室の内容を変えると新しい 1 件になるが、入院は前の 1 件を指し続ける。同じ場所の版の中から、その日の内容を返す（BR-277）。
 * いくつの入院でも、決まった本数の SQL で読む。
 */
class PlaceVersions private constructor(private val wards: Map<Long, Ward>, private val rooms: Map<Long, Room>) {
    private val wardsByPlace = wards.values.groupBy { it.placeId }
    private val roomsByPlace = rooms.values.groupBy { it.placeId }

    /** その日に有効な版がなければ、渡した番号の内容を返す */
    fun wardOn(wardId: Long, on: LocalDate): Ward = wards.getValue(wardId).let { ward -> if (on in ward.period) ward else wardsByPlace.getValue(ward.placeId).firstOrNull { on in it.period } ?: ward }

    fun roomOn(roomId: Long, on: LocalDate): Room = rooms.getValue(roomId).let { room -> if (on in room.period) room else roomsByPlace.getValue(room.placeId).firstOrNull { on in it.period } ?: room }

    /** 調べた病室の、すべての版の番号 */
    val roomIds: Set<Long> get() = rooms.keys
    fun isSameRoom(a: Long, b: Long) = rooms.getValue(a).placeId == rooms.getValue(b).placeId
    fun nameOf(roomId: Long): String = rooms.getValue(roomId).name

    /** 期間の中で有効だった版。始まりの早い順 */
    fun wardsBetween(wardId: Long, period: Period): List<Ward> = wards.getValue(wardId).let { ward ->
        wardsByPlace.getValue(ward.placeId).filter { it.period.overlaps(period) }.sortedBy { it.validFrom ?: LocalDate.MIN }.ifEmpty { listOf(ward) }
    }

    companion object {
        fun of(wardIds: Collection<Long>, roomIds: Collection<Long>): PlaceVersions {
            val rooms = RoomTable.listByIds(roomIds).values.map { it.placeId }.toSet()
            val sameRooms = if (rooms.isEmpty()) emptyList() else RoomTable.list { (RoomTable.id inList rooms) or (RoomTable.firstVersionId inList rooms) }
            val wards = WardTable.listByIds(wardIds).values.map { it.placeId }.toSet()
            val sameWards = if (wards.isEmpty()) emptyList() else WardTable.list { (WardTable.id inList wards) or (WardTable.firstVersionId inList wards) }
            return PlaceVersions(sameWards.associateBy { it.id }, sameRooms.associateBy { it.id })
        }
    }
}

class HospitalSettingsQuery : Query {
    @GraphQLDescription("UC-001：医療機関と、すべての病棟・病室を見る")
    fun hospitalSettings() = HospitalSettings(
        MedicalInstitutionTable.get(actor().medicalInstitutionId),
        withRooms(WardTable.listAll()) { true },
    )

    @GraphQLDescription("UC-001 BR-001：その日に患者を入れられる病棟と病室")
    fun availableWards(on: LocalDate): List<WardWithRooms> =
        withRooms(WardTable.listAll().filter { on in it.period }) { on in it.period }

    private fun withRooms(wards: List<Ward>, isShown: (Room) -> Boolean): List<WardWithRooms> {
        val rooms = RoomTable.listAll().filter(isShown).groupBy { it.wardId }
        return wards.map { WardWithRooms(it, rooms[it.id].orEmpty()) }
    }
}

class HospitalSettingsMutation(private val setupKey: SetupKey, private val identityProvider: IdentityProvider) : Mutation {
    @PublicOperation
    @GraphQLDescription("UC-001：最初の医療機関と、そのシステム管理者を登録する。環境変数で渡した鍵が必要")
    fun setUpMedicalInstitution(
        setupKey: String,
        medicalInstitution: MedicalInstitutionInput,
        administrator: StaffInput,
    ): MedicalInstitution {
        this.setupKey.verify(setupKey)
        checkInstitution(medicalInstitution)
        val id = nextInstitutionId()
        return withInstitution(id) {
            MedicalInstitutionTable.insert {
                it[MedicalInstitutionTable.id] = id
                MedicalInstitutionTable.write(it, medicalInstitution.toRecord(id))
            }
            val staff = StaffRegistry.add(administrator)
            StaffPermissionPermission.entries
                .filter { it != StaffPermissionPermission.定期処方締切の設定 || staff.role == StaffRole.医師 }
                .forEach { StaffPermissionTable.add(StaffPermission(0, staff.id, it, staff.id)) }
            DocumentTypes.addFixed()
            Measurements.addStandard()
            // オーダーのモジュールが、食事の項目と撮影の装置の最初の一覧を入れる（UC-010）
            enqueue(Topic.医療機関の登録, id)
            identityProvider.invite(staff.email, id)
            MedicalInstitutionTable.get(id)
        }
    }

    @GraphQLDescription("UC-001：医療機関の情報を変える")
    fun updateMedicalInstitution(input: MedicalInstitutionInput): MedicalInstitution {
        requirePermission(MASTER_EDIT)
        checkInstitution(input)
        return MedicalInstitutionTable.save(input.toRecord(institutionId()))
    }

    @GraphQLDescription("UC-001：病棟を登録する")
    fun registerWard(input: WardInput): Ward {
        requirePermission(MASTER_EDIT)
        return addWard(input)
    }

    @GraphQLDescription("UC-001：病棟の内容を、適用日から変える。元の内容は適用日の前日で終わる")
    fun changeWard(wardId: Long, effectiveFrom: LocalDate, input: WardInput): Ward {
        requirePermission(MASTER_EDIT)
        val old = WardTable.lock(wardId)
        requireLaterThanStart(old.validFrom, effectiveFrom)
        val rooms = RoomTable.list { RoomTable.wardId eq wardId }.filter { it.validTo == null || it.validTo >= effectiveFrom }
        WardTable.save(old.copy(validTo = effectiveFrom.minusDays(1)))
        val new = addWard(input.copy(validFrom = effectiveFrom), old)
        for (room in rooms) {
            val isStarted = room.validFrom == null || room.validFrom < effectiveFrom
            if (isStarted) {
                RoomTable.save(room.copy(validTo = effectiveFrom.minusDays(1)))
                RoomTable.add(room.copy(id = 0, wardId = new.id, validFrom = effectiveFrom, firstVersionId = room.placeId))
            } else {
                // まだ始まっていない版は、番号を変えずに新しい病棟へ移す
                RoomTable.save(room.copy(wardId = new.id))
            }
        }
        return new
    }

    @GraphQLDescription("UC-001：病棟の使用を終える。終了日までは使える")
    fun endWard(wardId: Long, lastDay: LocalDate): Ward {
        requirePermission(MASTER_EDIT)
        val ward = WardTable.lock(wardId)
        if (ward.validFrom != null && lastDay < ward.validFrom) reject("終了日が開始日より前です")
        RoomTable.list { RoomTable.wardId eq wardId }
            .filter { it.validTo == null || it.validTo > lastDay }
            .forEach { RoomTable.save(it.copy(validTo = maxOf(lastDay, it.validFrom ?: lastDay))) }
        return WardTable.save(ward.copy(validTo = lastDay))
    }

    @GraphQLDescription("UC-001：病室を登録する")
    fun registerRoom(wardId: Long, input: RoomInput): Room {
        requirePermission(MASTER_EDIT)
        return addRoom(wardId, input)
    }

    @GraphQLDescription("UC-001：病室の病床数や差額を、適用日から変える。元の内容は適用日の前日で終わる")
    fun changeRoom(roomId: Long, effectiveFrom: LocalDate, input: RoomInput): Room {
        requirePermission(MASTER_EDIT)
        val old = RoomTable.lock(roomId)
        requireLaterThanStart(old.validFrom, effectiveFrom)
        RoomTable.save(old.copy(validTo = effectiveFrom.minusDays(1)))
        return addRoom(old.wardId, input.copy(validFrom = effectiveFrom), old)
    }

    @GraphQLDescription("UC-001 A1：病室の使用を停止する。終了日の翌日から患者を入れない")
    fun endRoom(roomId: Long, lastDay: LocalDate): Room {
        requirePermission(MASTER_EDIT)
        val room = RoomTable.lock(roomId)
        if (room.validFrom != null && lastDay < room.validFrom) reject("終了日が開始日より前です")
        return RoomTable.save(room.copy(validTo = lastDay))
    }

    private fun addWard(input: WardInput, previous: Ward? = null): Ward {
        val period = Period(input.validFrom, input.validTo)
        validate {
            check(input.name.isNotBlank()) { "病棟名を入力してください" }
            check(period.isOrdered) { "終了日が開始日より前です" }
            check(WardTable.list { WardTable.name eq input.name }.none { it.period.overlaps(period) }) {
                "同じ名前の病棟と期間が重なります"
            }
            check(previous == null || WardCensus.sameWards(previous).none { it.period.overlaps(period) }) { "この病棟には、適用日より後に始まる内容がすでにあります" }
        }
        return WardTable.add(
            Ward(0, institutionId(), input.name, input.isCommunityCare, input.wardType, input.isDpc, input.validFrom, input.validTo, previous?.placeId),
        )
    }

    private fun addRoom(wardId: Long, input: RoomInput, previous: Room? = null): Room {
        val ward = WardTable.lock(wardId)
        val period = Period(input.validFrom, input.validTo)
        validate {
            check(input.name.isNotBlank()) { "病室名を入力してください" }
            check(input.bedCount in 1..99) { "病床数は 1～99 にしてください" }
            check(input.roomCharge == null || input.roomCharge >= BigDecimal.ZERO) { "差額は 0 円以上にしてください" }
            check(period.isOrdered) { "終了日が開始日より前です" }
            check(period.overlaps(ward.period)) { "病室の期間が、病棟の期間と重なりません" }
            val sameName = RoomTable.list { (RoomTable.wardId eq wardId) and (RoomTable.name eq input.name) }
            check(sameName.none { it.period.overlaps(period) }) { "同じ名前の病室と期間が重なります" }
            check(previous == null || RoomTable.getAll(WardCatalog.sameRoomIds(previous.id).toList()).none { it.period.overlaps(period) }) { "この病室には、適用日より後に始まる内容がすでにあります" }
        }
        return RoomTable.add(
            Room(0, wardId, input.name, input.bedCount, input.areaPerBed, input.roomCharge, input.memo, input.validFrom, input.validTo, previous?.placeId),
        )
    }

    private fun requireLaterThanStart(validFrom: LocalDate?, effectiveFrom: LocalDate) {
        if (validFrom != null && effectiveFrom <= validFrom) reject("適用日は、いまの内容の開始日より後にしてください")
    }

    private fun checkInstitution(input: MedicalInstitutionInput) = validate {
        check(input.institutionCode.isNotBlank()) { "医療機関番号を入力してください" }
        check(input.name.isNotBlank()) { "医療機関名を入力してください" }
        check(input.address.isNotBlank()) { "住所を入力してください" }
        check(isPhoneNumber(input.phoneNumber)) { "電話番号の形が正しくありません" }
    }

    private fun MedicalInstitutionInput.toRecord(id: Long) = MedicalInstitution(
        id, institutionCode, name, address, phoneNumber, accidentInsuranceCode, isTaxExempt, taxExemptFrom, administratorName, isRefillEnabled, overdueAfterMinutes, annualAmbulanceCount,
        outpatientDocuments.distinct().joinToString(DOCUMENT_SEPARATOR), skipsZeroInvoice, hintStartedOn,
    )

    private fun nextInstitutionId(): Long = TransactionManager.current().exec(
        "SELECT nextval(pg_get_serial_sequence('medical_institution', 'id'))",
    ) { rs -> rs.next(); rs.getLong(1) } ?: notFound("番号")
}

const val MASTER_EDIT = "マスター編集"

private val PHONE = Regex("[0-9][0-9-]{8,18}[0-9]")
fun isPhoneNumber(value: String) = PHONE.matches(value)

/** 最初の医療機関を登録するための鍵。設定が空なら、誰も登録できない */
class SetupKey(private val expected: String) {
    fun verify(given: String) {
        val isValid = expected.isNotEmpty() && MessageDigest.isEqual(expected.toByteArray(), given.toByteArray())
        if (!isValid) reject("設定用の鍵が正しくありません", code = ErrorCode.FORBIDDEN)
    }
}
