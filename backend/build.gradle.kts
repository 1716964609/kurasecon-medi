
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(ktorLibs.plugins.ktor)
}

group = "com.sunlightjetrans.henrypoc"
version = "1.0.0-SNAPSHOT"

application {
    mainClass = "io.ktor.server.netty.EngineMain"
}

kotlin {
    jvmToolchain(21)
}
dependencies {
    implementation(ktorLibs.server.config.yaml)
    implementation(ktorLibs.server.core)
    implementation(ktorLibs.server.netty)
    implementation(libs.logback.classic)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.ktor)
    implementation(libs.koin.logger.slf4j)
    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.exposed.java.time)
    implementation(libs.graphql.kotlin.ktor.server)
    implementation(libs.postgresql)
    implementation(libs.hikari)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)

    testImplementation(kotlin("test"))
    testImplementation(ktorLibs.server.testHost)
}

/** GraphQL のスキーマを書き出す。データベースもサーバーも要らない */
fun JavaExec.exportsSchemaTo(file: Provider<RegularFile>) {
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "com.sunlightjetrans.henrypoc.SchemaExportKt"
    outputs.file(file)
    argumentProviders.add(CommandLineArgumentProvider { listOf(file.get().asFile.absolutePath) })
}

val schemaFile = layout.projectDirectory.file("schema.graphql")
val currentSchemaFile = layout.buildDirectory.file("graphql/schema.graphql")

tasks.register<JavaExec>("exportGraphqlSchema") {
    group = "graphql"
    description = "GraphQL のスキーマを schema.graphql に書き出す"
    exportsSchemaTo(provider { schemaFile })
}

val generateCurrentGraphqlSchema = tasks.register<JavaExec>("generateCurrentGraphqlSchema") {
    description = "比べるために、いまのコードのスキーマを build/ に書き出す"
    exportsSchemaTo(currentSchemaFile)
}

val checkGraphqlSchema = tasks.register("checkGraphqlSchema") {
    group = "verification"
    description = "schema.graphql が、いまのコードのスキーマと同じかを確かめる"
    dependsOn(generateCurrentGraphqlSchema)
    // 同じ実行で書き出すときは、書き出した後に比べる
    mustRunAfter("exportGraphqlSchema")
    val committed = schemaFile.asFile
    val current = currentSchemaFile
    doLast {
        if (!committed.exists() || committed.readText() != current.get().asFile.readText()) {
            throw GradleException("backend/schema.graphql が古いです。./gradlew exportGraphqlSchema を実行し、変わったファイルをコミットしてください")
        }
    }
}

tasks.check { dependsOn(checkGraphqlSchema) }

tasks.test {
    // データベース henrypoc_test を共有するので、一つの JVM で順番に実行する
    maxParallelForks = 1
    systemProperty("user.timezone", "Asia/Tokyo")
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
