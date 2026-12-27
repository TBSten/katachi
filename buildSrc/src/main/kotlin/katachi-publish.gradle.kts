// Must not apply a Kotlin plugin: `:katachi-gradle-plugin` is Java only, and kotlin-stdlib would end up in its POM.
package buildsrc.convention

import com.vanniktech.maven.publish.GradlePlugin
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinJvm
import com.vanniktech.maven.publish.SourcesJar

plugins {
    id("com.vanniktech.maven.publish")
}

// 座標。group は namespace として Central Portal で検証済み、version は gradle/libs.versions.toml の
// katachi（このリポジトリのモジュールは全部同じ版で出す）。
group = "me.tbsten.katachi"
//
// `-Pkatachi.publishVersion=<版>` は、その版で出す。sample/kotlin-toolchain が作業ツリーの katachi を Maven Local から
// 読むための口（Kotlin Toolchain には composite build が無く、Central に出ている版と同じ番号だと、どちらを読んだか
// 分からなくなる）。本番の公開では付けない。
version = providers.gradleProperty("katachi.publishVersion").orNull
    ?: extensions.getByType<VersionCatalogsExtension>().named("libs").findVersion("katachi").get().requiredVersion

mavenPublishing {
    // Central は sources jar と javadoc jar の両方を必須にしている。
    //
    // どの platform になるかはモジュールによって違う。`:katachi` と `:katachi-konsist` は
    // 素の Kotlin/JVM ライブラリ。`:katachi-gradle-plugin` は `java-gradle-plugin` を適用して
    // いて、あちらが同じ `java` component から `pluginMaven` publication を、さらに登録した
    // plugin id ごとに `<name>PluginMarkerMaven` を作る。ここで `KotlinJvm` を選ぶと
    // `maven` という **2つ目の** publication が同じ座標で生え、両方がアップロードされる。
    // `GradlePlugin` なら `java-gradle-plugin` が作った publication を装飾するだけで、
    // marker は除外される（GradlePlugin.configure -> mavenPublicationsWithoutPluginMarker）。
    //
    // この判定は convention の適用時に走るので、モジュール側の plugins { } では
    // `java-gradle-plugin` を **この convention より先に** 書くこと。下の afterEvaluate が
    // 書き間違いを声に出して落とす。
    if (project.plugins.hasPlugin("java-gradle-plugin")) {
        // Java しか持たないモジュールなので javadoc は Dokka ではなく素の javadoc タスク。
        configure(GradlePlugin(javadocJar = JavadocJar.Javadoc(), sourcesJar = SourcesJar.Sources()))
    } else {
        // タスク名は "dokkaGenerate" ではなく "dokkaGeneratePublicationJavadoc"。
        // "dokkaGenerate" は DokkaBasePlugin が作る素の lifecycle タスク（DokkaBaseTask）で、
        // 自身は @OutputDirectory を1つも持たない（dependsOn で個々の generatePublication
        // タスクを束ねているだけ）。JavadocJar.Dokka(taskName) は素朴に
        // `from(tasks.named(taskName))` するだけなので、"dokkaGenerate" を渡すと
        // 依存タスクは走るが jar の中身が空になる
        // （com.vanniktech.maven.publish.tasks.JavadocJar$Companion.dokkaJavadocJar のソースで確認済み）。
        // "dokkaGeneratePublicationJavadoc" は @OutputDirectory を持つ実体のタスクなので中身が入る。
        //
        // sourcesJar に Boolean を渡す overload は 0.37.0 で deprecated。
        // `SourcesJar.Sources()` は primary constructor の既定値と同じ意味。
        configure(
            KotlinJvm(
                javadocJar = JavadocJar.Dokka("dokkaGeneratePublicationJavadoc"),
                sourcesJar = SourcesJar.Sources(),
            ),
        )
    }

    publishToMavenCentral()

    // `-Pkatachi.skipSigning` を付けたときだけ署名しない。GPG 鍵が無い環境でも
    // `./gradlew publishToMavenLocal -Pkatachi.skipSigning` でローカル検証ができるように
    // するため。タスク名は見ないので、付けずに publishToMavenLocal すると署名しようとして
    // signatory が無いと落ちる。CI の本番公開ではこのプロパティを付けないので必ず署名する。
    if (!providers.gradleProperty("katachi.skipSigning").isPresent) {
        signAllPublications()
    }

    pom {
        // artifactId はモジュール名がそのまま入る
        // （katachi / katachi-konsist / katachi-konture / katachi-gradle-plugin）。
        // plugin marker だけは me.tbsten.katachi:me.tbsten.katachi.gradle.plugin という
        // 別座標になるが、name / description / licenses / developers / scm はこの pom { } が
        // 全 publication に配るので marker にも入る。
        name.set(project.name)
        description.set(
            when (project.name) {
                "katachi-konsist" ->
                    "Konsist backend for katachi. Adds `konsist { }` so an architecture " +
                        "definition can constrain what a file declares, not just where it lives."

                "katachi-konture" ->
                    "Konture backend for katachi. Adds `konture { }` so an architecture " +
                        "definition can apply Konture's rules to the files a role covers."

                "katachi-json" ->
                    "JSON backend for katachi. Adds `jsonFileContent { }` and `jsonFileSchema(...)` so an " +
                        "architecture definition can constrain what the JSON files of a role hold."

                "katachi-yaml" ->
                    "YAML backend for katachi. Adds `yamlFileContent { }` and `yamlFileSchema(...)` so an " +
                        "architecture definition can constrain what the YAML files of a role hold."

                "katachi-xml" ->
                    "XML backend for katachi. Adds `xmlFileContent { }` so an architecture " +
                        "definition can constrain what the XML files of a role hold."

                "katachi-markdown" ->
                    "Markdown backend for katachi. Adds `markdownFileContent { }` so an architecture " +
                        "definition can constrain the front matter, headings and links of the Markdown files of a role."

                "katachi-script" ->
                    "The `katachi` command. What `katachi.main.kts` pulls in with " +
                        "`@file:DependsOn`: the install kit's subcommands, written in Kotlin."

                "katachi-gradle-plugin" ->
                    "Gradle plugin for katachi. Registers one task per katachi processor " +
                        "(katachiDocs, katachiTemplate, ...), each running it against the " +
                        "architecture definition on the module's test runtime classpath."

                else ->
                    "Declare your Android/KMP project architecture in a Kotlin DSL and check " +
                        "the whole tree against it, deny by default."
            },
        )
        inceptionYear.set("2026")
        url.set("https://github.com/TBSten/katachi")

        licenses {
            license {
                name.set("MIT License")
                url.set("https://github.com/TBSten/katachi/blob/main/LICENSE")
                distribution.set("repo")
            }
        }

        developers {
            developer {
                id.set("TBSten")
                name.set("tbsten")
                url.set("https://github.com/TBSten")
            }
        }

        scm {
            url.set("https://github.com/TBSten/katachi")
            connection.set("scm:git:git://github.com/TBSten/katachi.git")
            developerConnection.set("scm:git:ssh://git@github.com/TBSten/katachi.git")
        }
    }
}

// `java-gradle-plugin` をこの convention より後ろに書くと、上の分岐は静かに KotlinJvm 側へ
// 落ちて `maven` と `pluginMaven` が同じ座標で2つ生える。Central へ2回上がるまで誰も
// 気づけないので、configure 時に落とす。
//
// `withPlugin` は、すでに適用済みならこの場で、まだなら適用された時に呼ばれる。ここまで読み進めた時点で
// 上の分岐は終わっているので、あとから呼ばれたなら適用順が逆だったということになる。
var conventionApplied = false
pluginManager.withPlugin("java-gradle-plugin") {
    check(!conventionApplied) {
        "${project.path}: apply `java-gradle-plugin` before " +
            "`buildsrc.convention.katachi-publish`. Applied the other way round this module " +
            "publishes the same coordinates twice, as `maven` and as `pluginMaven`."
    }
}
conventionApplied = true
