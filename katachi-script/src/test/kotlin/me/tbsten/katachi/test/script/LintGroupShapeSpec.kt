package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.nio.file.Path

/** `lint` on the shape of the definition: names, one Role per file, flat groups, shared words, documented = false (KATACHI-362, KATACHI-461). */
class LintGroupShapeSpec : FreeSpec({
    "小文字で始まる Role・group の名前を UpperCamelCase の案と一緒に指摘する（KATACHI-362）" {
        val project = gradleProject("MetaGroup.kt" to "// Meta")
        val gradle = FakeGradle(
            json = definitionJson(
                groups = listOf(groupJson("meta", "MetaGroup.kt")),
                roles = listOf(
                    roleJson("License", "MetaGroup.kt", line = 2, groupPath = listOf("meta"), layout = listOf(layoutFile("LICENSE"))),
                    roleJson("gitIgnore", "MetaGroup.kt", line = 3, groupPath = listOf("meta"), layout = listOf(layoutFile(".gitignore"))),
                ),
            ),
        )
        val run = runCapturing(project, listOf("lint"), gradle = gradle, env = preferences(project, "\"oneRolePerFile\": \"no\""))
        run.status shouldBe 0
        run.out shouldContain "小文字で始まる Role・group の名前が 2 件あります。"
        run.out shouldContain "MetaGroup.kt:1 group \"meta\"（→ \"Meta\"）"
        run.out shouldContain "MetaGroup.kt:3 Role \"gitIgnore\"（→ \"GitIgnore\"）"
        run.out shouldNotContain "Role \"License\"（→"
    }

    "1 ファイルに Role が 2 つあれば分けていないと指摘し、oneRolePerFile = no なら黙る" {
        val project = gradleProject("Both.kt" to "// Both")
        val gradle = FakeGradle(
            json = definitionJson(
                roles = listOf(
                    roleJson("B", "Both.kt", line = 2, layout = listOf(layoutFile("src/B.kt"))),
                    roleJson("A", "Both.kt", line = 1, layout = listOf(layoutFile("src/A.kt"))),
                ),
            ),
        )
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.out shouldContain "分けていないファイル（1 ファイルに Role か group が 2 つ以上）が 1 件あります"
        run.out shouldContain "Both.kt: Role \"A\", Role \"B\""

        val quiet = runCapturing(project, listOf("lint"), gradle = gradle, env = preferences(project, "\"oneRolePerFile\": \"no\""))
        quiet.out shouldContain "見つかりませんでした（2 件を走査）"
    }

    "補助ファイルだけの Role と ignore() だけの Role は documented = false の候補にし、書いてあれば外す" {
        val project = gradleProject("ReadmeRole.kt" to "// Readme", "BuildOutputRole.kt" to "// BuildOutput")
        fun gradle(readmeDocumented: Boolean?) = FakeGradle(
            json = definitionJson(
                roles = listOf(
                    roleJson("Readme", "ReadmeRole.kt", documented = readmeDocumented, layout = listOf(layoutFile("README.md"))),
                    roleJson("BuildOutput", "BuildOutputRole.kt", documented = false, layout = listOf(layoutIgnore("build"))),
                    roleJson("Sources", "BuildOutputRole.kt", line = 2, layout = listOf(layoutIgnore("generated"))),
                ),
            ),
        )
        val run = runCapturing(project, listOf("lint"), gradle = gradle(null), env = preferences(project, "\"oneRolePerFile\": \"no\""))
        run.out shouldContain "documented = false の候補が 2 件あります"
        run.out shouldContain "Role \"Readme\"（README）"
        run.out shouldContain "Role \"Sources\"（ignore()）"
        run.out shouldNotContain "Role \"BuildOutput\"（"

        val written = runCapturing(project, listOf("lint"), gradle = gradle(false), env = preferences(project, "\"oneRolePerFile\": \"no\""))
        written.out shouldNotContain "Role \"Readme\"（README）"
    }

    "1 Role 1 ファイルに分けた定義でも、group の documented = false と group 直下の Role 数を見る" {
        val project = gradleProject("meta/MetaGroup.kt" to "// Meta", *(1..8).map { "meta/Doc${it}Role.kt" to "// Doc$it" }.toTypedArray())
        val gradle = FakeGradle(
            json = definitionJson(
                groups = listOf(groupJson("Meta", "MetaGroup.kt", documented = false)),
                roles = (1..8).map { roleJson("Doc$it", "Doc${it}Role.kt", groupPath = listOf("Meta"), layout = listOf(layoutFile("README$it.md"))) },
            ),
        )
        val run = runCapturing(project, listOf("lint"), gradle = gradle)
        run.status shouldBe 0
        run.out shouldNotContain "documented = false の候補"
        run.out shouldContain "MetaGroup.kt:1 group \"Meta\"（Role 8 個）"
    }

    "Role が 6 個以上並ぶ平たい group を指摘し、nestedGroups = no なら黙る" {
        val roles = (1..6).map { roleJson("R$it", "FeatureGroup.kt", line = it + 1, groupPath = listOf("Feature"), layout = listOf(layoutFile("src/R$it.kt"))) }
        val project = gradleProject("FeatureGroup.kt" to "// Feature")
        val gradle = FakeGradle(json = definitionJson(groups = listOf(groupJson("Feature", "FeatureGroup.kt")), roles = roles))
        val run = runCapturing(project, listOf("lint"), gradle = gradle, env = preferences(project, "\"oneRolePerFile\": \"no\""))
        run.out shouldContain "平たい group（直下に Role が 6 個以上あり、group を含まない）が 1 件あります"
        run.out shouldContain "FeatureGroup.kt:1 group \"Feature\"（Role 6 個）"

        val quiet = runCapturing(project, listOf("lint"), gradle = gradle, env = preferences(project, "\"nestedGroups\": \"no\", \"oneRolePerFile\": \"no\""))
        quiet.out shouldNotContain "平たい group"
    }

    "Role が 5 個までなら平たい group とは言わない" {
        val roles = (1..5).map { roleJson("R$it", "FeatureGroup.kt", line = it + 1, groupPath = listOf("Feature"), layout = listOf(layoutFile("src/R$it.kt"))) }
        val project = gradleProject("FeatureGroup.kt" to "// Feature")
        val gradle = FakeGradle(json = definitionJson(groups = listOf(groupJson("Feature", "FeatureGroup.kt")), roles = roles))
        runCapturing(project, listOf("lint"), gradle = gradle, env = preferences(project, "\"oneRolePerFile\": \"no\"")).out shouldNotContain "平たい group"
    }

    "同じ接頭辞・接尾辞の Role が 3 つ並ぶ group を指摘し、nestedGroups = no なら黙る（KATACHI-461）" {
        val names = listOf("UserTest", "OrderTest", "CartTest", "ViewModel", "ViewState")
        val roles = names.mapIndexed { i, n -> roleJson(n, "FeatureGroup.kt", line = i + 2, groupPath = listOf("Feature"), layout = listOf(layoutFile("src/$n.kt"))) }
        val project = gradleProject("FeatureGroup.kt" to "// Feature")
        val gradle = FakeGradle(json = definitionJson(groups = listOf(groupJson("Feature", "FeatureGroup.kt")), roles = roles))
        val run = runCapturing(project, listOf("lint"), gradle = gradle, env = preferences(project, "\"oneRolePerFile\": \"no\""))
        run.out shouldContain "同じ語で始まる・終わる Role が 3 個以上並ぶ group が 1 件あります"
        run.out shouldContain "接尾辞 \"Test\": UserTest, OrderTest, CartTest"
        run.out shouldNotContain "接頭辞 \"View\""
        run.out shouldNotContain "平たい group"

        val quiet = runCapturing(project, listOf("lint"), gradle = gradle, env = preferences(project, "\"nestedGroups\": \"no\", \"oneRolePerFile\": \"no\""))
        quiet.out shouldNotContain "同じ語で始まる"
    }

    "接頭辞の判定は camel case の語ごと（Testing と Test は同じ語として数えない）" {
        val names = listOf("TestA", "TestingB", "TesterC", "AppViewModel", "UiViewModel")
        val roles = names.mapIndexed { i, n -> roleJson(n, "FeatureGroup.kt", line = i + 2, groupPath = listOf("Feature"), layout = listOf(layoutFile("src/$n.kt"))) }
        val project = gradleProject("FeatureGroup.kt" to "// Feature")
        val gradle = FakeGradle(json = definitionJson(groups = listOf(groupJson("Feature", "FeatureGroup.kt")), roles = roles))
        runCapturing(project, listOf("lint"), gradle = gradle, env = preferences(project, "\"oneRolePerFile\": \"no\"")).out shouldNotContain "同じ語で始まる"
    }

    "group を含む group は、Role が 8 個以上あっても平たいとは言わない" {
        val roles = (1..8).map { roleJson("R$it", "FeatureGroup.kt", line = it + 1, groupPath = listOf("Feature"), layout = listOf(layoutFile("src/R$it.kt"))) }
        val project = gradleProject("FeatureGroup.kt" to "// Feature")
        val gradle = FakeGradle(
            json = definitionJson(
                groups = listOf(groupJson("Feature", "FeatureGroup.kt"), groupJson("Sub", "FeatureGroup.kt", line = 20, path = listOf("Feature", "Sub"))),
                roles = roles,
            ),
        )
        runCapturing(project, listOf("lint"), gradle = gradle, env = preferences(project, "\"oneRolePerFile\": \"no\"")).out shouldNotContain "平たい group"
    }
})

/** `KATACHI_WORKDIR` pointing at a working directory whose check list records [project] and [preferences]. */
internal fun preferences(project: Path, preferences: String): Map<String, String> {
    val workdir = workdirWith("""{"meta": {"projectRoot": "$project"}, "preferences": {$preferences}, "steps": []}""")
    return mapOf("KATACHI_WORKDIR" to workdir.toString())
}
