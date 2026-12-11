package me.tbsten.katachi.test.diff

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.processor.internal.process
import tools.jackson.databind.json.JsonMapper

/** File names, refs and subjects that look like markup stay text in the HTML and the Markdown table. */
@OptIn(ExperimentalKatachiApi::class)
class DiffReportEscapingSpec : FreeSpec({
    val arch = architecture {
        files = wholeTree()
        "Presentation".group {
            "ViewModel".role { layout { "app" / "**" / "*ViewModel.kt".file() } }
            "Screen".role { layout { "app" / "**" / "*Screen.kt".file() } }
        }
        "Domain".group {
            "UseCase".role { layout { "domain" / "*UseCase.kt".file() } }
        }
        "Root".role { layout { "gradlew".file(); ".gitignore".file() } }
    }

    "ファイル名・ref・コミットの件名にプレースホルダと同じ綴りがあっても、HTML には文字のまま出る" {
        withRepository { repo ->
            repo.commit("initial")
            repo.git("checkout", "-q", "-b", "topic-{{DATA}}")
            val names = listOf("misc/{{DATA}}.txt", "misc/{{COMMITS}}.txt", "misc/{{ROWS}}.txt")
            for (name in names) repo.write(name, "a\n")
            // The subject would close a double-quoted attribute and add attributes of its own.
            val subject = "\" tabindex=0 autofocus onfocus=alert(document.title) x=\""
            repo.commit(subject)
            val before = repo.git("rev-parse", "HEAD~1").trim()
            val after = repo.git("rev-parse", "HEAD").trim()

            val html = arch.reportOn(repo, after = "topic-{{DATA}}").html

            for (name in names) {
                html shouldContain "data-key=\"file:$name\""
                html shouldContain "data-full=\"$name\" data-short=\"$name\">$name</code>"
            }
            html shouldContain "<title>Architecture diff: HEAD~1 (${before.take(7)})..topic-{{DATA}} (${after.take(7)})</title>"
            // Nothing but the rows is in the table: no commit list, no commit data, no attribute the report does not write.
            val rows = html.substringAfter("<tbody>").substringBefore("</tbody>")
            rows shouldNotContain "<details"
            rows shouldNotContain "\"omitted\""
            for (row in Regex("<tr [^>]*>").findAll(rows)) {
                row.value shouldNotContain "onfocus"
                row.value shouldNotContain "autofocus"
            }
            html.split("<details class=\"commits\">").size shouldBe 2
            html shouldContain "<span class=\"subject\">&quot; tabindex=0 autofocus onfocus=alert(document.title) x=&quot;</span>"
            // The commit data is in its own script element, once, and reads back as written.
            html.split("\"omitted\":").size shouldBe 2
            val data = JsonMapper().readValue(
                html.substringAfter("<script type=\"application/json\" id=\"diff-data\">").substringBefore("</script>"),
                Any::class.java,
            )
            data.at("commits", 0, "subject") shouldBe subject
            (data.at("files") as? Map<*, *>).orEmpty().keys shouldBe names.toSet()
        }
    }

    "未追跡のバイナリは、コミット済みのものと同じく行数ではなく binary と出す" {
        withRepository { repo ->
            repo.commit("initial")
            // The start of a PNG: its newline bytes would otherwise be counted as lines.
            repo.dir.resolve("notes").mkdirs()
            repo.dir.resolve("notes/logo.png").writeBytes(byteArrayOf(-0x77, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x0A, 0x0A))

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            out.resolve("diff-report.md").readText() shouldContain "| &nbsp;&nbsp;└ `notes/logo.png` _(untracked)_ | ⬜ | binary | |"
            out.resolve("diff-report.html").readText() shouldContain "data-binary=\"true\" data-key=\"file:notes/logo.png\""
        }
    }

    "パスに | や ` があっても、Markdown の表のセルもコードの囲みも崩れない" {
        withRepository { repo ->
            repo.commit("initial")
            repo.write("notes/a|b.txt", "a\n")
            repo.write("notes/`x`.txt", "x\n")
            repo.commit("change")
            val before = repo.git("rev-parse", "HEAD~1").trim()
            val after = repo.git("rev-parse", "HEAD").trim()

            val out = repo.dir.resolve("out")
            arch.process(
                DiffReport,
                DiffReport.Args(before = "HEAD~1", after = "HEAD", markdownOutputFile = out.resolve("diff-report.md").path, htmlOutputFile = out.resolve("diff-report.html").path),
                RealFileSystem(repo.dir),
            ).getOrThrow()

            // GitHub ends a table cell at a bare `|` even inside a code span; `\|` shows as `|`.
            val summary = out.resolve("diff-report.md").readText()
            summary shouldContain "| &nbsp;&nbsp;└ `notes/a\\|b.txt` _(added)_ |"
            summary shouldContain "| &nbsp;&nbsp;└ ``notes/`x`.txt`` _(added)_ |"
            val listing = out.resolve("diff-report.files-in-no-role.md").readText()
            listing shouldContain "| `notes/a\\|b.txt` _(added)_ | +1&nbsp;-0 | `git diff $before..$after -- 'notes/a\\|b.txt'` |"
            listing shouldContain "| ``notes/`x`.txt`` _(added)_ | +1&nbsp;-0 | ``git diff $before..$after -- 'notes/`x`.txt'`` |"
        }
    }
})

private fun Any?.at(vararg path: Any): Any? = path.fold(this) { node, key ->
    when (key) {
        is String -> (node as? Map<*, *>)?.get(key)
        is Int -> (node as? List<*>)?.getOrNull(key)
        else -> null
    }
}
