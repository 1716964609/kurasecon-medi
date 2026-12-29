package com.sunlightjetrans.henrypoc.billing

import com.sunlightjetrans.henrypoc.karte.CheckDigit

/** オンライン請求システム（審査支払機関）。ファイルを受け取り、受理のときの検査の結果を返す */
interface OnlineClaims {
    /** 検査で見つかったエラー。なければ受理される */
    fun examine(file: ByteArray): List<String>
}

/** 本物には接続せず、ファイルの形式だけを検査する（C-003） */
class SimulatedOnlineClaims : OnlineClaims {
    override fun examine(file: ByteArray): List<String> {
        val text = file.toString(UkeText.CHARSET)
        if (!text.endsWith("\r\n\u001A")) return listOf("ファイルの終わりの記号がありません")
        val records = text.removeSuffix("\r\n\u001A").split("\r\n").map { it.split(",") }
        if (records.first()[0] != "IR" || records.last()[0] != "GO") return listOf("医療機関情報または診療報酬請求書のレコードがありません")
        val receipts = records.drop(1).dropLast(1).fold(mutableListOf<MutableList<List<String>>>()) { all, record ->
            if (record[0] == "RE") all += mutableListOf(record) else all.lastOrNull()?.add(record)
            all
        }
        val total = receipts.sumOf { receipt -> (receipt.firstOrNull { it[0] == "HO" } ?: receipt.firstOrNull { it[0] == "KO" })?.get(5)?.toLongOrNull() ?: 0L }
        return receipts.flatMap { receipt -> errorsOf(receipt).map { "レセプト番号 ${receipt.first()[1]}：$it" } } + listOfNotNull(
            "レセプトがありません".takeIf { receipts.isEmpty() },
            "請求書の件数または点数が、レセプトの合計と合いません".takeIf { records.last()[1] != "${receipts.size}" || records.last()[2] != "$total" },
        )
    }

    private fun errorsOf(receipt: List<List<String>>): List<String> {
        fun all(kind: String) = receipt.filter { it[0] == kind }
        return listOfNotNull(
            "保険者または公費のレコードがありません".takeIf { all("HO").isEmpty() && all("KO").isEmpty() },
            "傷病名がありません".takeIf { all("SY").isEmpty() },
            "診療行為、医薬品、特定器材のどれもありません".takeIf { listOf("SI", "IY", "TO").all { all(it).isEmpty() } },
            "保険者番号の検証番号が合いません".takeIf { all("HO").any { !CheckDigit.isValid(it[1].trim()) } },
            "公費の負担者番号の検証番号が合いません".takeIf { all("KO").any { !CheckDigit.isValid(it[1].trim()) } },
        )
    }
}
