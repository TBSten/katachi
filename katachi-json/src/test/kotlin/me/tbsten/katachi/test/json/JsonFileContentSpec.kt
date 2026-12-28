@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.json

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.KatachiDuplicateFileConstraintNameException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.json.jsonFile
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException
import me.tbsten.katachi.json.jsonFileContent
import me.tbsten.katachi.test.fixture.fixtureProject

/**
 * `jsonFileContent { }` end to end: a real fixture project, the definition, and what the check reports.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.json.test` にしてはいけない。
 * captureDeclarationSite() が自分のフレームを読み飛ばし、宣言位置が kotest 内部を指す。
 */
class JsonFileContentSpec : FreeSpec({
    fun violationsOf(json: String, block: me.tbsten.katachi.filecontent.FileContentScope.() -> Unit): List<String> =
        fixtureProject("src/package.json" to json) { root ->
            val definition = architecture {
                files = wholeTree()
                "Manifest".role {
                    layout {
                        // The fixture's own project root marker, which the whole tree walk sees.
                        "gradlew".file()
                        "src" {
                            "package".jsonFile()
                            jsonFileContent(block)
                        }
                    }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck())
                .filterIsInstance<UnsatisfiedFileConstraint>()
                .map { "${it.declaration} ${it.reasons.joinToString { reason -> reason.toString() }}" }
        }

    "allow した member だけを持つ JSON は違反にならない" {
        violationsOf("""{ "name": "app", "version": "1.0.0" }""") {
            required("name") { string() }
            allow("version") { string("*.*.*") }
        }.shouldBeEmpty()
    }

    "どの行も許さない member は違反になる (deny by default)" {
        val violations = violationsOf("""{ "name": "app", "private": true }""") {
            required("name") { string() }
        }
        violations shouldHaveSize 1
        violations.single() shouldContain "private"
    }

    "required の member が無いと違反になる" {
        val violations = violationsOf("""{ "version": "1.0.0" }""") {
            required("name") { string() }
            allow("version")
        }
        violations shouldHaveSize 1
        violations.single() shouldContain "name"
    }

    "値の型が違うと違反になる" {
        val violations = violationsOf("""{ "name": 1 }""") {
            required("name") { string() }
        }
        violations shouldHaveSize 1
    }

    "壊れた JSON は構文エラーの違反になり、行番号が付く" {
        val violations = violationsOf(
            """
                {
                  "name": "app",
                }
            """.trimIndent(),
        ) {
            allow("name")
        }
        violations shouldHaveSize 1
        violations.single() shouldContain "Invalid JSON (line 3)"
    }

    "同じ key が 2 回あると違反になる" {
        val violations = violationsOf("""{ "name": "a", "name": "b" }""") {
            allow("name")
        }
        violations shouldHaveSize 1
        violations.single() shouldContain "name"
    }

    "ルートが配列でも array { } で検査できる" {
        violationsOf("""[1, 2, 3]""") {
            array { items { number() }; count(1..5) }
        }.shouldBeEmpty()
    }

    "違反は、block ではなく違反を決めた行を Declared at に出す" {
        fixtureProject("package.json" to """{ "name": 1 }""") { root ->
            lateinit var keyLine: DeclarationSite
            val definition = architecture {
                files = wholeTree()
                "Manifest".role {
                    layout { "gradlew".file(); "package".jsonFile() }
                    jsonFileContent {
                        required("name") { string() }.also { keyLine = DeclarationSite.capture() }
                    }
                }
            }
            val violation = definition.validate(RealFileSystem(root), FileConstraintCheck())
                .filterIsInstance<UnsatisfiedFileConstraint>().single()
            violation.ruleDeclaredAt shouldBe keyLine
            violation.declaredAt.lineNumber shouldBe keyLine.lineNumber - 1
        }
    }

    "Role の .json 以外のファイルは読まない" {
        fixtureProject("package.json" to """{ "name": "app" }""", "README.md" to "# app\n") { root ->
            val definition = architecture {
                files = wholeTree()
                "Manifest".role {
                    // `gradlew` and the README are files of the role too, and neither is JSON.
                    layout { "gradlew".file(); "README.md".file(); "package".jsonFile() }
                    jsonFileContent { required("name") { string() } }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck()).shouldBeEmpty()
        }
    }

    "ファイルがあるのに .json が 1 つも無いと、検査できなかったと報告する" {
        fixtureProject(".babelrc" to """{ "presets": [] }""") { root ->
            val definition = architecture {
                files = wholeTree()
                "Babel".role {
                    layout { "gradlew".file(); ".babelrc".file() }
                    jsonFileContent { allow("presets") }
                }
            }
            val cause = definition.validate(RealFileSystem(root), FileConstraintCheck())
                .filterIsInstance<UncheckedFileConstraint>().single().cause
                .shouldBeInstanceOf<KatachiContentNoMatchingFilesException>()
            cause.role shouldBe "Babel"
            cause.constraintName shouldBe "jsonFileContent"
            cause.extensions shouldBe listOf(".json")
            cause.given shouldBe 2
            cause.message shouldContain "none of them a .json file"
        }
    }

    "まだファイルが無い場所の block は何も報告しない" {
        fixtureProject { root ->
            val definition = architecture {
                files = wholeTree()
                "Root".role { layout { "gradlew".file() } }
                "Config".role {
                    layout { "config" / "*".jsonFile() }
                    jsonFileContent { allow("name") }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck()).shouldBeEmpty()
        }
    }

    "名前の無い jsonFileContent { } を 1 つの Role に 2 つ書くと、fileConstraint { } ではなく jsonFileContent { } として断る" {
        val thrown = shouldThrow<KatachiDuplicateFileConstraintNameException> {
            architecture {
                "Manifest".role {
                    jsonFileContent { allow("name") }
                    jsonFileContent { allow("version") }
                    layout { "package".jsonFile() }
                }
            }
        }
        thrown.name shouldBe "jsonFileContent"
        thrown.firstKind shouldBe "jsonFileContent { }"
        thrown.kind shouldBe "jsonFileContent { }"
        thrown.message.orEmpty().lines().last() shouldBe
            "Give each a distinct name, as in \"<what it checks>\".jsonFileContent { }. " +
            "A jsonFileContent { } written without a name is named \"jsonFileContent\"."
    }
})
