package com.sunlightjetrans.kurasecon.medi.karte

import java.math.BigDecimal

/** 事故ごとの、自院が計算した診療費の累計（BR-328）。計算はレセコンが持つので、ここには口だけを置く（C-002） */
fun interface AccidentTotals {
    fun of(accidentIds: Collection<Long>): Map<Long, BigDecimal>
}
