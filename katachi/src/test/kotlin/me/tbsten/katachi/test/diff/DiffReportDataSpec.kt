package me.tbsten.katachi.test.diff

import com.networknt.schema.InputFormat
import com.networknt.schema.Schema
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.processor.internal.process
import tools.jackson.databind.json.JsonMapper
import tools.jackson.dataformat.yaml.YAMLMapper

private fun Schema.problemsIn(text: String, format: InputFormat): List<String> = validate(text, format).map { it.toString() }

// Maps, lists and plain values, so the JSON and the YAML compare with `shouldBe`.
private fun parseJson(text: String): Any? = JsonMapper().readValue(text, Any::class.java)

private fun parseYaml(text: String): Any? = YAMLMapper().readValue(text, Any::class.java)

private fun Any?.at(vararg path: Any): Any? = path.fold(this) { node, key ->
    when (key) {
        is String -> (node as? Map<*, *>)?.get(key)
        is Int -> (node as? List<*>)?.getOrNull(key)
        else -> null
    }
}

private fun Any?.without(key: String): Map<*, *> = (this as? Map<*, *>).orEmpty() - key

@OptIn(ExperimentalKatachiApi::class)
class DiffReportDataSpec : FreeSpec({
    "group → role → ファイルの木を、同じ中身の JSON と YAML に書く" {
        withDataRepository { repo ->
            repo.write("app/home/HomeViewModel.kt", "class HomeViewModel\n")
            repo.write("app/home/OldScreen.kt", "fun Screen() {\n    val a = 1\n    val b = 2\n}\n")
            repo.commit("initial")
            repo.write("app/home/HomeViewModel.kt", "class HomeViewModel {\n    val a = 1\n}\n")
            repo.git("mv", "app/home/OldScreen.kt", "app/home/HomeScreen.kt")
            repo.write("notes.txt", "no role\n")
            repo.write("generated/Api.kt", "a\nb\n")
            repo.commit("change")
            val before = repo.git("rev-parse", "HEAD~1").trim()
            val after = repo.git("rev-parse", "HEAD").trim()

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(
                    before = "HEAD~1",
                    after = "HEAD",
                    markdown = false,
                    html = false,
                    jsonOutputFile = out.resolve("diff-report.json").path,
                    yamlOutputFile = out.resolve("diff-report.yaml").path,
                ),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            out.list().orEmpty().sorted() shouldBe listOf("diff-report.json", "diff-report.yaml")
            val jsonText = out.resolve("diff-report.json").readText()
            val yamlText = out.resolve("diff-report.yaml").readText()
            schema.problemsIn(jsonText, InputFormat.JSON).shouldBeEmpty()
            schema.problemsIn(yamlText, InputFormat.YAML).shouldBeEmpty()
            val json = parseJson(jsonText)
            parseYaml(yamlText) shouldBe json

            json.at("schemaVersion") shouldBe 1
            json.at("range") shouldBe mapOf(
                "label" to "HEAD~1 (${before.take(7)})..HEAD (${after.take(7)})",
                "before" to "HEAD~1",
                "after" to "HEAD",
                "beforeSha" to before,
                "afterSha" to after,
                "pullRequest" to null,
                "repositoryUrl" to null,
                "projectPath" to "",
            )
            json.at("summary") shouldBe mapOf(
                "fileCount" to 4,
                "added" to 6,
                "deleted" to 1,
                "roleCount" to 3,
                "changedRoleCount" to 2,
                "changedRoles" to listOf("Presentation.ViewModel", "Presentation.Screen"),
                "noRoleFileCount" to 1,
                "baselinedFileCount" to 0,
                "noRoleDeletedFileCount" to 0,
                "ignoredFileCount" to 1,
                "fullImportanceLines" to 400,
                "maxImportance" to 5,
            )
            // The definition's order: the top level roles, then the groups. An unchanged role is there too.
            json.at("nodes", 0).without("files") shouldBe mapOf(
                "type" to "role", "name" to "Root", "qualifiedName" to "Root", "title" to null, "changed" to false,
                "fileCount" to 0, "added" to 0, "deleted" to 0, "score" to 0.0, "importance" to 0, "weight" to 1.0,
            )
            json.at("nodes", 0, "files") shouldBe emptyList<Any?>()
            json.at("nodes", 1).without("children") shouldBe mapOf(
                "type" to "group", "name" to "Presentation", "qualifiedName" to "Presentation", "title" to "画面", "changed" to true,
                "fileCount" to 2, "added" to 3, "deleted" to 1, "score" to 8.0, "importance" to 1,
            )
            json.at("nodes", 1, "children", 0).without("files") shouldBe mapOf(
                "type" to "role", "name" to "ViewModel", "qualifiedName" to "Presentation.ViewModel", "title" to null, "changed" to true,
                "fileCount" to 1, "added" to 3, "deleted" to 1, "score" to 8.0, "importance" to 1, "weight" to 2.0,
            )
            json.at("nodes", 1, "children", 0, "files", 0) shouldBe mapOf(
                "path" to "app/home/HomeViewModel.kt",
                "previousPath" to null,
                "status" to "modified",
                "binary" to false,
                "added" to 3,
                "deleted" to 1,
                "score" to 8.0,
                "importance" to 1,
                "githubUrl" to null,
                "gitDiffCommand" to "git diff $before..$after -- app/home/HomeViewModel.kt",
            )
            json.at("nodes", 1, "children", 1, "files", 0, "path") shouldBe "app/home/HomeScreen.kt"
            json.at("nodes", 1, "children", 1, "files", 0, "previousPath") shouldBe "app/home/OldScreen.kt"
            json.at("nodes", 1, "children", 1, "files", 0, "status") shouldBe "renamed"
            json.at("noRole").without("files") shouldBe mapOf("fileCount" to 1, "added" to 1, "deleted" to 0)
            json.at("noRole", "files", 0, "path") shouldBe "notes.txt"
            json.at("noRole", "files", 0, "status") shouldBe "added"
            json.at("baselined") shouldBe mapOf("fileCount" to 0, "added" to 0, "deleted" to 0, "files" to emptyList<Any?>())
            json.at("noRoleDeleted") shouldBe mapOf("fileCount" to 0, "added" to 0, "deleted" to 0, "files" to emptyList<Any?>())
            json.at("ignored").without("files") shouldBe mapOf("fileCount" to 1, "added" to 2, "deleted" to 0)
            json.at("ignored", "files", 0, "path") shouldBe "generated/Api.kt"

            // Keys plain, text always quoted, so a SHA of digits alone or a role named "No" stays text.
            yamlText shouldContain "schemaVersion: 1\nrange:\n  label: \"HEAD~1 (${before.take(7)})..HEAD (${after.take(7)})\"\n"
            yamlText shouldContain "  afterSha: \"$after\"\n  pullRequest: null\n"
            yamlText shouldContain "  - type: \"group\"\n    name: \"Presentation\"\n    qualifiedName: \"Presentation\"\n    title: \"画面\"\n    changed: true\n"
            yamlText shouldContain "          - path: \"app/home/HomeViewModel.kt\"\n            previousPath: null\n            status: \"modified\"\n"
            yamlText shouldContain "    score: 8.0\n    importance: 1\n    children:\n      - type: \"role\"\n"
            yamlText shouldContain "    weight: 1.0\n    files: []\n"
        }
    }
})
