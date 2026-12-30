package com.sunlightjetrans.henrypoc.billing

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.henrypoc.common.RecordTable
import com.sunlightjetrans.henrypoc.karte.DiseaseMaster
import com.sunlightjetrans.henrypoc.karte.DiseaseMasterTable
import com.sunlightjetrans.henrypoc.order.MedicalProcedureMaster
import com.sunlightjetrans.henrypoc.order.MedicalProcedureMasterTable
import com.sunlightjetrans.henrypoc.order.MedicineMaster
import com.sunlightjetrans.henrypoc.order.MedicineMasterTable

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

    private fun <R : Any> RecordTable<R>.inOrder(ids: List<Long>): List<R> = listByIds(ids).let { found -> ids.distinct().mapNotNull(found::get) }
}
