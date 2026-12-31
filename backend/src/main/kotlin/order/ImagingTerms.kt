package com.sunlightjetrans.kurasecon.medi.order

/** 撮影の装置と照射オーダーで使う言葉（docs/score-references.md の第 2 節と第 4 節）。点数は、ここではなくマスターにある */
enum class ImagingDeviceMethod {
    単純撮影, 特殊撮影, 造影剤使用撮影, 乳房撮影, 透視, CT, MRI;

    /** CT と MRI。造影の有無だけを選び、枚数と造影の方法を尋ねない */
    val isTomography get() = this == CT || this == MRI

    /** 枚数が必要なエックス線の撮影（BR-257） */
    val needsImageCount get() = !isTomography && this != 透視
}

/** 写真診断の区分。部位だけに入る */
enum class ImagingOptionDiagnosisClass { `頭部・胸部・腹部・脊椎`, その他 }

/** 造影の方法（BR-258） */
enum class ImagingOrderDetailContrastMethod { 点滴注射, 動脈注射, 注腸, その他の注入, 嚥下造影, 手技なし }

/** 血液製剤の種類（BR-254） */
enum class FacilityMedicineBloodKind { `赤血球・全血`, 血小板, 血漿 }

object ImagingPerformances {
    private val CT = listOf("128 列以上", "64 列以上 128 列未満", "16 列以上 64 列未満", "4 列以上 16 列未満", "イからニまで以外")
    private val MRI = listOf("3 テスラ以上", "1.5 テスラ以上 3 テスラ未満", "1 または 2 以外")
    val ALL = CT + MRI

    /** その撮影の方法で選べる性能。CT と MRI だけにある */
    fun of(method: ImagingDeviceMethod): List<String> = when (method) {
        ImagingDeviceMethod.CT -> CT
        ImagingDeviceMethod.MRI -> MRI
        else -> emptyList()
    }
}
