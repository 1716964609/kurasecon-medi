package com.sunlightjetrans.kurasecon.medi.common

import java.io.ByteArrayOutputStream

/** 認証アプリに鍵を登録するときの書き方（RFC 4648）。末尾の「=」は付けない */
object Base32 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private const val BITS = 5

    fun encode(bytes: ByteArray): String = buildString {
        var buffer = 0
        var bits = 0
        for (byte in bytes) {
            buffer = (buffer shl Byte.SIZE_BITS) or (byte.toInt() and 0xff)
            bits += Byte.SIZE_BITS
            while (bits >= BITS) {
                bits -= BITS
                append(ALPHABET[(buffer shr bits) and 0x1f])
            }
            buffer = buffer and ((1 shl bits) - 1)
        }
        if (bits > 0) append(ALPHABET[(buffer shl (BITS - bits)) and 0x1f])
    }

    fun decode(text: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (char in text) {
            val value = ALPHABET.indexOf(char)
            // 鍵の値は、エラーの文に入れない
            require(value >= 0) { "Base32 に使えない文字があります" }
            buffer = (buffer shl BITS) or value
            bits += BITS
            if (bits >= Byte.SIZE_BITS) {
                bits -= Byte.SIZE_BITS
                bytes.write(buffer shr bits)
                buffer = buffer and ((1 shl bits) - 1)
            }
        }
        return bytes.toByteArray()
    }
}
