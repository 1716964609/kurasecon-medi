package com.sunlightjetrans.kurasecon.medi.karte

import com.expediagroup.graphql.generator.annotations.GraphQLDescription
import com.expediagroup.graphql.server.operations.Mutation
import com.expediagroup.graphql.server.operations.Query
import com.sunlightjetrans.kurasecon.medi.common.institutionId
import com.sunlightjetrans.kurasecon.medi.common.validate
import org.jetbrains.exposed.v1.core.eq

/** 記録の分類（記録タブ）。四つは固定で、医療機関を登録したときに作る */
object DocumentTypes {
    val FIXED = listOf("入院", "看護", "リハビリ", "手術")

    fun addFixed() = FIXED.forEachIndexed { i, name -> ClinicalDocumentTypeTable.add(ClinicalDocumentType(0, institutionId(), name, true, i + 1)) }
}

data class RecordTemplateInput(
    @GraphQLDescription("記録の分類") val clinicalDocumentTypeId: Long,
    val name: String,
    @GraphQLDescription("記録の書き始めに使う文章") val content: String,
)

class RecordTemplateQuery : Query {
    @GraphQLDescription("記録の分類（記録タブ）")
    fun clinicalDocumentTypes(): List<ClinicalDocumentType> = ClinicalDocumentTypeTable.listAll().sortedBy { it.sortOrder }

    @GraphQLDescription("UC-012：記録テンプレート")
    fun recordTemplates(clinicalDocumentTypeId: Long? = null): List<RecordTemplate> =
        if (clinicalDocumentTypeId == null) {
            RecordTemplateTable.listAll()
        } else {
            RecordTemplateTable.list { RecordTemplateTable.clinicalDocumentTypeId eq clinicalDocumentTypeId }
        }
}

class RecordTemplateMutation : Mutation {
    @GraphQLDescription("UC-012：記録テンプレートを登録する")
    fun registerRecordTemplate(input: RecordTemplateInput): RecordTemplate = RecordTemplateTable.add(checked(input, 0))

    @GraphQLDescription("UC-012：記録テンプレートを変える。書き終えた記録は変わらない")
    fun updateRecordTemplate(id: Long, input: RecordTemplateInput): RecordTemplate {
        RecordTemplateTable.lock(id)
        return RecordTemplateTable.save(checked(input, id))
    }

    @GraphQLDescription("UC-012：記録テンプレートを削除する")
    fun removeRecordTemplate(id: Long): Boolean {
        RecordTemplateTable.remove(id)
        return true
    }

    private fun checked(input: RecordTemplateInput, id: Long): RecordTemplate {
        ClinicalDocumentTypeTable.get(input.clinicalDocumentTypeId)
        validate {
            check(input.name.isNotBlank()) { "テンプレートの名称を入力してください" }
            check(input.content.isNotBlank()) { "テンプレートの内容を入力してください" }
        }
        return RecordTemplate(id, input.clinicalDocumentTypeId, input.name, input.content)
    }
}
