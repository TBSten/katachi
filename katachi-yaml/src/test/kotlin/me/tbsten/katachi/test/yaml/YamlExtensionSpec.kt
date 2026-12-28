@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.yaml

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.dsl.yaml.yamlFile
import me.tbsten.katachi.dsl.yaml.ymlFile
import me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException
import me.tbsten.katachi.filecontent.KatachiContentSkippedFilesException
import me.tbsten.katachi.test.fixture.fixtureProject
import me.tbsten.katachi.yaml.yamlFileContent
import me.tbsten.katachi.yaml.yamlFileSchema
import me.tbsten.katachi.yaml.ymlFileContent
import me.tbsten.katachi.yaml.ymlFileSchema

/**
 * Which of `.yaml` and `.yml` each spelling reads: `yamlFileContent` / `ymlFileContent`, their
 * `include…` flags, and the same for the schema checks.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.yaml.test` にしてはいけない。
 * captureDeclarationSite() が自分のフレームを読み飛ばし、宣言位置が kotest 内部を指す。
 */
class YamlExtensionSpec : FreeSpec({
    // Both files break the rule each test writes (`name` is required), so a file is in the result exactly when it was read.
    fun violationsOf(vararg paths: String, declare: context(FileConstraintScope) () -> Unit): List<Violation> =
        fixtureProject(*paths.map { it to "port: 80" }.toTypedArray()) { root ->
            val definition = architecture {
                files = wholeTree()
                "Root".role { layout { "gradlew".file() } }
                "Workflow".role {
                    layout { "workflows" { "*".yamlFile(); "*".ymlFile() } }
                    declare()
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck())
        }

    fun List<Violation>.readFiles(): List<String> = filterIsInstance<UnsatisfiedFileConstraint>().map { it.path }.distinct().sorted()

    val both = arrayOf("workflows/a.yaml", "workflows/b.yml")
    val schema = Json.parseToJsonElement("""{ "required": ["name"] }""")

    "yamlFileContent は .yaml だけを読む" {
        violationsOf(*both) {
            yamlFileContent { required("name"); anythingElse() }
            ymlFileContent { allow("port") } // reads the .yml, so that nothing is left unread
        }.readFiles() shouldContainExactly listOf("workflows/a.yaml")
    }

    "yamlFileContent(includeYml = true) は .yml も読む" {
        violationsOf(*both) { yamlFileContent(includeYml = true) { required("name"); anythingElse() } }.readFiles() shouldContainExactly both.toList()
    }

    "ymlFileContent は .yml だけを読む" {
        violationsOf(*both) {
            ymlFileContent { required("name"); anythingElse() }
            yamlFileContent { allow("port") }
        }.readFiles() shouldContainExactly listOf("workflows/b.yml")
    }

    "ymlFileContent(includeYaml = true) は .yaml も読む" {
        violationsOf(*both) { ymlFileContent(includeYaml = true) { required("name"); anythingElse() } }.readFiles() shouldContainExactly both.toList()
    }

    "名前つきの block も同じ絞り方で、名前に block の種類が付く" {
        val violations = violationsOf(*both) {
            "a workflow has a name".ymlFileContent { required("name"); anythingElse() }
            "a workflow has a name".yamlFileContent { required("name"); anythingElse() }
        }.filterIsInstance<UnsatisfiedFileConstraint>()
        violations.map { "${it.constraintName} ${it.path}" }.sorted() shouldContainExactly listOf(
            "a workflow has a name (yamlFileContent) workflows/a.yaml",
            "a workflow has a name (ymlFileContent) workflows/b.yml",
        )
    }

    "名前の無い yamlFileContent と ymlFileContent は 1 つの Role に並べられる" {
        violationsOf(*both) {
            yamlFileContent { required("name"); anythingElse() }
            ymlFileContent { allow("port") }
        }.readFiles() shouldContainExactly listOf("workflows/a.yaml")
    }

    "yamlFileSchema と ymlFileSchema も、同じ決まりで読むファイルを選ぶ" {
        violationsOf(*both) {
            yamlFileSchema(schema)
            ymlFileContent { allow("port") }
        }.readFiles() shouldContainExactly listOf("workflows/a.yaml")
        violationsOf(*both) { yamlFileSchema(schema, includeYml = true) }.readFiles() shouldContainExactly both.toList()
        violationsOf(*both) {
            ymlFileSchema(schema)
            yamlFileContent { allow("port") }
        }.readFiles() shouldContainExactly listOf("workflows/b.yml")
        violationsOf(*both) { ymlFileSchema(schema, includeYaml = true) }.readFiles() shouldContainExactly both.toList()
    }

    "読む block の無い .yml が同じ Role にあると、黙って飛ばさず止まる" {
        val cause = violationsOf(*both) { yamlFileContent { required("name"); anythingElse() } }
            .filterIsInstance<UncheckedFileConstraint>().single().cause
            .shouldBeInstanceOf<KatachiContentSkippedFilesException>()
        cause.skipped shouldBe listOf("workflows/b.yml")
        cause.message shouldContain "`ymlFileContent { }` or `yamlFileContent(includeYml = true) { }`"
        violationsOf(*both) { ymlFileContent { required("name"); anythingElse() } }
            .filterIsInstance<UncheckedFileConstraint>().single().cause
            .shouldBeInstanceOf<KatachiContentSkippedFilesException>().skipped shouldBe listOf("workflows/a.yaml")
    }

    ".yml しか無い場所の yamlFileContent は、読めるつづりを添えて報告する" {
        val cause = violationsOf("workflows/b.yml") { yamlFileContent { required("name") } }
            .filterIsInstance<UncheckedFileConstraint>().single().cause
            .shouldBeInstanceOf<KatachiContentNoMatchingFilesException>()
        cause.extensions shouldBe listOf(".yaml")
        cause.given shouldBe 1
        cause.message shouldContain "`ymlFileContent { }` or `yamlFileContent(includeYml = true) { }`"
    }

    ".yaml しか無い場所の ymlFileSchema も同じように報告する" {
        val cause = violationsOf("workflows/a.yaml") { ymlFileSchema(schema) }
            .filterIsInstance<UncheckedFileConstraint>().single().cause
            .shouldBeInstanceOf<KatachiContentNoMatchingFilesException>()
        cause.alternatives shouldBe listOf("yamlFileSchema(...)", "ymlFileSchema(..., includeYaml = true)")
    }

    "まだファイルが無い場所の block は何も報告しない" {
        violationsOf { yamlFileContent { required("name") } }.shouldBeEmpty()
    }
})
