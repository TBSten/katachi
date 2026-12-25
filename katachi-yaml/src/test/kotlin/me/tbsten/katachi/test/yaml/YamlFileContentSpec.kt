@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.yaml

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.InternalKatachiApi
import kotlinx.serialization.json.Json
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.filecontent.FileContentScope
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.dsl.yaml.yamlFile
import me.tbsten.katachi.test.fixture.fixtureProject
import me.tbsten.katachi.yaml.yamlFileContent
import me.tbsten.katachi.yaml.yamlFileSchema

/**
 * `yamlFileContent { }` and `yamlFileSchema(...)` end to end, on a real fixture project.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.yaml.test` にしてはいけない。
 * captureDeclarationSite() が自分のフレームを読み飛ばし、宣言位置が kotest 内部を指す。
 */
class YamlFileContentSpec : FreeSpec({
    fun run(yaml: String, vararg extra: Pair<String, String>, declare: context(FileConstraintScope) () -> Unit): List<String> =
        fixtureProject("src/config.yaml" to yaml, *extra) { root ->
            val definition = architecture {
                files = wholeTree()
                "Config".role {
                    layout {
                        // The fixture's own project root marker, which the whole tree walk sees.
                        "gradlew".file()
                        "schema.json".file()
                        "src" {
                            "config".yamlFile()
                            declare()
                        }
                    }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck())
                .filterIsInstance<UnsatisfiedFileConstraint>()
                .map { "${it.declaration} @${it.line} ${it.reasons.joinToString { reason -> reason.text }}" }
        }

    fun content(yaml: String, block: FileContentScope.() -> Unit): List<String> = run(yaml) { yamlFileContent(block = block) }

    val schema = """{ "type": "object", "required": ["name"], "properties": { "name": { "type": "string" }, "port": { "type": "integer" } } }"""

    "allow した key だけを持つ YAML は違反にならない" {
        content(
            """
                name: app
                port: 80
            """.trimIndent(),
        ) {
            required("name") { string() }
            allow("port") { number() }
        }.shouldBeEmpty()
    }

    "どの行も許さない key は違反になる (deny by default)" {
        val violations = content(
            """
                name: app
                private: true
            """.trimIndent(),
        ) { required("name") }
        violations shouldHaveSize 1
        violations.single() shouldContain "\$.private @2"
    }

    "\"80\" は文字列、80 は数値として検査される" {
        content("""port: "80"""") { allow("port") { number() } } shouldHaveSize 1
        content("port: 80") { allow("port") { number() } }.shouldBeEmpty()
    }

    "alias で展開された key も検査される" {
        content(
            """
                base: &b
                  host: h
                use: *b
            """.trimIndent(),
        ) {
            allow("base") { obj { allow("host") } }
            allow("use") { obj { allow("port") } }
        } shouldHaveSize 1
    }

    "yamlFileSchema は値のスキーマで検査し、違反に YAML の行がつく" {
        val violations = run(
            """
                name: app
                port: eighty
            """.trimIndent(),
            "schema.json" to schema,
        ) {
            yamlFileSchema(Json.parseToJsonElement(schema))
        }
        violations shouldHaveSize 1
        violations.single() shouldContain "\$.port @2"
    }

    "yamlFileSchema はプロジェクト相対パスのスキーマも読む" {
        run("port: 80", "schema.json" to schema) { yamlFileSchema("schema.json") } shouldHaveSize 1
    }

    "壊れた YAML は構文エラーの違反になる" {
        content(
            """
                a: [1, 2
                b: 3
            """.trimIndent(),
        ) { allow("a") } shouldHaveSize 1
    }
})
