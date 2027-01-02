
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(ktorLibs.plugins.ktor)
}

group = "com.sunlightjetrans.kurasecon.medi"
version = "1.0.0-SNAPSHOT"

application {
    mainClass = "io.ktor.server.netty.EngineMain"
}

kotlin {
    jvmToolchain(21)
}

/** 画面を試すための架空のデータ。サーバーには入れない */
val demo: SourceSet = sourceSets.create("demo") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations[demo.implementationConfigurationName].extendsFrom(configurations.implementation.get())
configurations[demo.runtimeOnlyConfigurationName].extendsFrom(configurations.runtimeOnly.get())
kotlin.target.compilations.named("demo") { associateWith(kotlin.target.compilations.getByName("main")) }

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

    "demoImplementation"(ktorLibs.server.testHost)

    testImplementation(demo.output)
    testImplementation(kotlin("test"))
    testImplementation(ktorLibs.server.testHost)
}

/** GraphQL のスキーマを書き出す。データベースもサーバーも要らない */
fun JavaExec.exportsSchemaTo(file: Provider<RegularFile>) {
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "com.sunlightjetrans.kurasecon.medi.SchemaExportKt"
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

/** テストを分けた組。「-PtestShard=1/4」なら、四つの組の 1 番目だけを動かす。付けなければ、すべてを動かす */
class TestShard(val number: Int, val count: Int)

val testShard: TestShard? = providers.gradleProperty("testShard").orNull?.let { text ->
    val (number, count) = Regex("([0-9]{1,3})/([0-9]{1,3})").matchEntire(text)?.destructured?.toList()?.map { it.toInt() } ?: listOf(0, 0)
    if (number !in 1..count) throw GradleException("testShard は「1/4」のように、組の番号と組の数で書いてください：$text")
    TestShard(number, count)
}

/**
 * クラスごとの組の番号。名前が Test で終わるクラスを名前の順に並べ、順に配る。同じユースケースのテストは重いものが続くので、隣どうしを別の組にする。
 * ほかの名前のクラスは 1 番目の組に入れるので、名前の付け方を間違えたテストも漏れない
 */
fun shardsOf(classDirectories: FileCollection, count: Int): Map<String, Int> {
    val classes = classDirectories.asFileTree.matching { include("**/*.class") }.let { tree ->
        val names = mutableListOf<String>()
        tree.visit { if (!isDirectory && '$' !in name) names += path.removeSuffix(".class") }
        names.distinct().sorted()
    }
    val (tests, others) = classes.partition { it.endsWith("Test") }
    return tests.withIndex().associate { (i, name) -> name to i % count + 1 } + others.associateWith { 1 }
}

/** 組の分け方に漏れと重なりがないことを、テスト（TestShardsTest）が読んで確かめる */
val listTestShards = tasks.register("listTestShards") {
    description = "四つの組に分けたときの、クラスごとの組の番号を、build/ に書き出す"
    val classes = sourceSets.test.get().output.classesDirs
    val list = layout.buildDirectory.file("test-shards/shards.txt")
    inputs.files(classes)
    outputs.file(list)
    doLast { list.get().asFile.writeText(shardsOf(classes, 4).entries.joinToString("\n") { (name, number) -> "$number ${name.replace('/', '.')}" }) }
}

// 組に分けたときは、1 番目の組だけで調べる
if (testShard == null || testShard.number == 1) tasks.check { dependsOn(checkGraphqlSchema) }

tasks.register<JavaExec>("loadDemoData") {
    group = "application"
    description = "画面を試すための架空のデータを、データベース kurasecon_medi に入れる。職員のパスワードは環境変数 KURASECON_DEMO_PASSWORD で渡す"
    classpath = demo.runtimeClasspath
    mainClass = "com.sunlightjetrans.kurasecon.medi.demo.MainKt"
}

/** 見本のデータのクラス。サーバーの jar には入れない */
val demoJar = tasks.register<Jar>("demoJar") {
    archiveClassifier = "demo"
    from(demo.output)
}

/** Gradle のないサーバーに置くもの。動かし方は README.md に書いた */
tasks.register<Sync>("demoDistribution") {
    group = "distribution"
    description = "サーバーの jar と、見本のデータを入れるプログラムを、build/distributions/release/ に出す"
    into(layout.buildDirectory.dir("distributions/release"))
    from(tasks.named<Jar>("shadowJar")) { rename { "backend.jar" } }
    into("demo") {
        from(demoJar)
        from(demo.runtimeClasspath - demo.output - sourceSets.main.get().runtimeClasspath)
    }
}

tasks.test {
    // データベース kurasecon_medi_test を共有するので、一つの JVM で順番に実行する
    maxParallelForks = 1
    systemProperty("user.timezone", "Asia/Tokyo")
    dependsOn(listTestShards)
    systemProperty("testShards", layout.buildDirectory.file("test-shards/shards.txt").get().asFile.absolutePath)
    if (testShard != null) {
        inputs.property("testShard", "${testShard.number}/${testShard.count}")
        val shards by lazy { shardsOf(sourceSets.test.get().output.classesDirs, testShard.count) }
        exclude { !it.isDirectory && it.name.endsWith(".class") && shards[it.path.removeSuffix(".class").substringBefore('$')] != testShard.number }
    }
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
