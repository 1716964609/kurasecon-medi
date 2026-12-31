package com.sunlightjetrans.kurasecon.medi.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.AppClock
import com.sunlightjetrans.kurasecon.medi.common.RecordTable
import com.sunlightjetrans.kurasecon.medi.common.contains
import com.sunlightjetrans.kurasecon.medi.common.isValidOn
import com.sunlightjetrans.kurasecon.medi.common.reject
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseMaster
import com.sunlightjetrans.kurasecon.medi.karte.DiseaseMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicalProcedureMasterTable
import com.sunlightjetrans.kurasecon.medi.order.MedicineMaster
import com.sunlightjetrans.kurasecon.medi.order.MedicineMasterTable
import java.time.LocalDate
import org.jetbrains.exposed.v1.core.and

/** 国のマスターの番号だけを持つ記録（算定ルールや検査項目など）の画面に、コードと名称を出す */
class NationalMasterLookupQuery : Query {
    @GraphQLDescription("UC-004：点数を、番号でまとめて読む。「準備中」の版と、終わった版の内容も返す。渡した順に並べ、ない番号は結果に入れない")
    fun medicalProcedures(ids: List<Long>): List<MedicalProcedureMaster> = MedicalProcedureMasterTable.inOrder(ids)

    @GraphQLDescription("UC-004：医薬品を、番号でまとめて読む。「準備中」の版と、終わった版の内容も返す。渡した順に並べ、ない番号は結果に入れない")
    fun medicines(ids: List<Long>): List<MedicineMaster> = MedicineMasterTable.inOrder(ids)

    @GraphQLDescription("UC-004：レセプトのコメントを、番号でまとめて読む。渡した順に並べ、ない番号は結果に入れない")
    fun comments(ids: List<Long>): List<CommentMaster> = CommentMasterTable.inOrder(ids)

    @GraphQLDescription("UC-004：病名を、番号でまとめて読む。渡した順に並べ、ない番号は結果に入れない")
    fun diseases(ids: List<Long>): List<DiseaseMaster> = DiseaseMasterTable.inOrder(ids)

    @GraphQLDescription("UC-010：採用薬を登録するときに、国の医薬品を名称で探す。自院で採用していない薬も返す。その日（省けば今日）に有効なものを、50 件まで返す")
    fun searchNationalMedicines(keyword: String, on: LocalDate? = null): List<MedicineMaster> {
        val word = requireWord(keyword, "薬の名称を入力してください")
        return MedicineMasterTable.list(MAX_FOUND) { (MedicineMasterTable.name contains word) and isValidOn(MedicineMasterTable.validFrom, MedicineMasterTable.validTo, on ?: AppClock.today()) }
    }

    @GraphQLDescription("UC-004：レセプトのコメントを、文面で探す。50 件まで返す")
    fun searchComments(keyword: String): List<CommentMaster> {
        val word = requireWord(keyword, "コメントの文面を入力してください")
        return CommentMasterTable.list(MAX_FOUND) { CommentMasterTable.text contains word }
    }

    private fun requireWord(keyword: String, message: String): String = keyword.trim().ifEmpty { reject(message) }

    private fun <R : Any> RecordTable<R>.inOrder(ids: List<Long>): List<R> = listByIds(ids).let { found -> ids.distinct().mapNotNull(found::get) }

    private companion object {
        const val MAX_FOUND = 50
    }
}
