package me.tbsten.katachi.test.diff

import com.networknt.schema.InputFormat
import com.networknt.schema.Schema
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.diff.internal.ChangeStatus
import me.tbsten.katachi.diff.internal.DiffRange
import me.tbsten.katachi.diff.internal.DiffReportModel
import me.tbsten.katachi.diff.internal.FileChange
import me.tbsten.katachi.diff.internal.GitHubRepository
import me.tbsten.katachi.diff.internal.PullRequest
import me.tbsten.katachi.diff.internal.diffReportData
import me.tbsten.katachi.diff.internal.renderJson
import me.tbsten.katachi.diff.internal.renderYaml
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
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

private fun Any?.paths(): List<Any?> = (this as? List<*>).orEmpty().map { it.at("path") }

/** Which formats the diff report writes, and what goes into its data. */
class DiffReportFormatsSpec : FreeSpec({
    "既定では 4 つの形式をすべて書き、json=false・yaml=false で JSON と YAML を止められる" {
        withDataRepository { repo ->
            repo.commit("initial")
            repo.write("app/home/HomeViewModel.kt", "a\n")
            repo.commit("change")

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(
                    before = "HEAD~1",
                    after = "HEAD",
                    markdownOutputFile = out.resolve("diff-report.md").path,
                    htmlOutputFile = out.resolve("diff-report.html").path,
                    jsonOutputFile = out.resolve("diff-report.json").path,
                    yamlOutputFile = out.resolve("diff-report.yaml").path,
                ),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            out.list().orEmpty().sorted() shouldBe
                listOf("diff-report.html", "diff-report.json", "diff-report.md", "diff-report.yaml")

            val markdownOnly = repo.dir.resolve("markdown-only")
            arch.process(
                DiffReport,
                DiffReport.Args(
                    before = "HEAD~1",
                    after = "HEAD",
                    html = false,
                    json = false,
                    yaml = false,
                    markdownOutputFile = markdownOnly.resolve("diff-report.md").path,
                    jsonOutputFile = markdownOnly.resolve("diff-report.json").path,
                    yamlOutputFile = markdownOnly.resolve("diff-report.yaml").path,
                ),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            markdownOnly.list().orEmpty().sorted() shouldBe listOf("diff-report.md")
        }
    }

    "JSON と YAML は maxFiles で切らず、作業ツリーの未追跡ファイルも全部載せる" {
        withDataRepository { repo ->
            repo.commit("initial")
            for (index in 1..4) repo.write("app/f$index/F${index}ViewModel.kt", "a\n".repeat(index))

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(
                    maxFiles = 1,
                    html = false,
                    yaml = false,
                    markdownOutputFile = out.resolve("diff-report.md").path,
                    jsonOutputFile = out.resolve("diff-report.json").path,
                ),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            out.resolve("diff-report.md").readText() shouldContain "Showing 1 of 4 files (maxFiles=1)."
            val json = parseJson(out.resolve("diff-report.json").readText())
            json.at("range", "after") shouldBe null
            json.at("range", "afterSha") shouldBe null
            // Most diff lines first, as the other formats list them.
            json.at("nodes", 1, "children", 0, "files").paths() shouldBe
                listOf("app/f4/F4ViewModel.kt", "app/f3/F3ViewModel.kt", "app/f2/F2ViewModel.kt", "app/f1/F1ViewModel.kt")
            json.at("nodes", 1, "children", 0, "files", 0, "status") shouldBe "untracked"
            json.at("nodes", 1, "children", 0, "files", 0, "gitDiffCommand") shouldBe
                "git diff --no-index -- /dev/null app/f4/F4ViewModel.kt"
        }
    }

    "プロジェクトがリポジトリの一部なら projectPath にその場所を書き、path はプロジェクトからのまま" {
        withDataRepository { repo ->
            repo.write("project/gradlew", "")
            repo.write("project/app/home/HomeViewModel.kt", "a\n")
            repo.commit("initial")
            repo.write("project/app/home/HomeViewModel.kt", "a\nb\n")
            repo.commit("change")

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(
                    before = "HEAD~1",
                    after = "HEAD",
                    markdown = false,
                    html = false,
                    yaml = false,
                    jsonOutputFile = out.resolve("diff-report.json").path,
                ),
                RealFileSystem(repo.dir.resolve("project")),
            ).getOrThrow()

            val json = parseJson(out.resolve("diff-report.json").readText())
            json.at("range", "projectPath") shouldBe "project"
            json.at("nodes", 1, "children", 0, "files", 0, "path") shouldBe "app/home/HomeViewModel.kt"
            "${json.at("nodes", 1, "children", 0, "files", 0, "gitDiffCommand")}" shouldContain "-- project/app/home/HomeViewModel.kt"
        }
    }

    "PR のレポートは pullRequest と、ファイルごとの GitHub のリンクを持つ" {
        // `pr=` goes through `gh pr view`, which a test repository cannot answer, so the range is built by hand.
        val base = "1".repeat(40)
        val head = "2".repeat(40)
        val noRole = FileChange("notes.txt", previousPath = null, added = 1, deleted = 0, binary = false, status = ChangeStatus.Added)
        val image = FileChange("docs/logo.png", previousPath = null, added = 0, deleted = 0, binary = true, status = ChangeStatus.Modified)
        val data = diffReportData(
            DiffReportModel(
                range = DiffRange(
                    before = base,
                    after = head,
                    separator = "...",
                    beforeSha = base,
                    afterSha = head,
                    pullRequest = PullRequest(number = 7, url = "https://github.com/example/app/pull/7"),
                    github = GitHubRepository(owner = "example", name = "app"),
                    repositoryPrefix = "",
                ),
                nodes = emptyList(),
                unassigned = listOf(noRole),
                changes = listOf(noRole, image),
                ignored = listOf(image),
            ),
        )

        schema.problemsIn(data.renderJson(), InputFormat.JSON).shouldBeEmpty()
        schema.problemsIn(data.renderYaml(), InputFormat.YAML).shouldBeEmpty()
        val json = parseJson(data.renderJson())
        parseYaml(data.renderYaml()) shouldBe json
        json.at("range", "label") shouldBe "PR #7"
        json.at("range", "pullRequest") shouldBe mapOf("number" to 7, "url" to "https://github.com/example/app/pull/7")
        json.at("range", "repositoryUrl") shouldBe "https://github.com/example/app"
        json.at("nodes") shouldBe emptyList<Any?>()
        "${json.at("noRole", "files", 0, "githubUrl")}" shouldContain "https://github.com/example/app/pull/7/files#diff-"
        json.at("noRole", "files", 0, "gitDiffCommand") shouldBe "git diff $base...$head -- notes.txt"
        json.at("ignored", "files", 0, "binary") shouldBe true
        json.at("ignored", "files", 0, "added") shouldBe 0
    }
})
