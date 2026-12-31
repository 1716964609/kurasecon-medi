package com.sunlightjetrans.kurasecon.medi

import com.expediagroup.graphql.generator.extensions.print
import com.expediagroup.graphql.server.ktor.GraphQL
import com.expediagroup.graphql.server.ktor.GraphQLConfiguration
import com.sunlightjetrans.kurasecon.medi.common.useOperationsOf
import io.ktor.server.config.MapApplicationConfig
import java.nio.file.Files
import java.nio.file.Path
import org.koin.dsl.koinApplication

/** 画面の開発で使う GraphQL のスキーマを、ファイルに書き出す。データベースにはつながない */
fun main(args: Array<String>) {
    // 操作を作るためだけの設定。値は使われない
    val config = MapApplicationConfig("setup.key" to "", "simulator.fileDirectory" to "build/unused-files", "simulator.maxFileBytes" to "0")
    val koin = koinApplication { modules(appModules(config)) }.koin
    val schema = GraphQL(GraphQLConfiguration(config).apply { useOperationsOf(koin) }).schema
    val file = Path.of(args.single()).toAbsolutePath()
    Files.createDirectories(file.parent)
    // 型と項目は名前の順に並ぶので、書いた順番を変えただけでは変わらない
    Files.writeString(file, schema.print().trimEnd() + "\n")
}
