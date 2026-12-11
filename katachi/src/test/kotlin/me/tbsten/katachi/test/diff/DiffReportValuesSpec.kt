package me.tbsten.katachi.test.diff

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.diff.KatachiDiffReportIoException
import me.tbsten.katachi.diff.KatachiInvalidDefinitionDiffWeightException
import me.tbsten.katachi.diff.KatachiInvalidDiffWeightException
import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.diff.internal.DiffData
import me.tbsten.katachi.diff.internal.diffRecord
import me.tbsten.katachi.diff.internal.renderJson
import me.tbsten.katachi.diff.internal.renderYaml
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.processor.internal.process
import tools.jackson.databind.json.JsonMapper
import tools.jackson.dataformat.yaml.YAMLMapper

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

/** How values are written in the diff report's YAML and JSON, and what makes writing them fail. */
class DiffReportValuesSpec : FreeSpec({
    "YAML は文字列を必ず引用符で囲み、別の値に読まれうる文字列も文字列のまま読める" {
        val texts = listOf(
            "ViewModel", "Presentation.ViewModel", "app/home/Home-View_Model.kt",
            "No", "on", "Y", "n", "yes", "OFF", "true", "False", "null", "NULL", "~",
            "", " ", " leading", "trailing ", "a: b", "a #b", "- a", "? a", "[a]", "{a}", "&a", "*a", "!a", "|", ">", "%a", "@a", "`a`",
            "12", "1.5", "0x1F", "1e3", "1_000", "1:30", "2026-11-16", ".inf", ".NaN", "-", "--", "...",
            "a\"b", "a\\b", "a'b", "a\nb", "a\tb", "a\rb", "\u0001", "a\u0085b", "a\u2028b", "\uFEFFa", "a\uFFFEb", "日本語", "…/home/Home.kt", "😀",
            "git diff 1..2 -- app/Home.kt",
        )
        val data = diffRecord {
            put("texts", texts.map(DiffData::Text))
            for ((index, text) in texts.withIndex()) put("k$index", text)
            put("No", "a key is text too")
            put("a b", "a key with a space")
        }

        val yaml = data.renderYaml()
        val parsed = parseYaml(yaml)
        parsed shouldBe parseJson(data.renderJson())
        parsed.at("texts") shouldBe texts
        parsed.at("No") shouldBe "a key is text too"
        yaml shouldContain "texts:\n  - \"ViewModel\"\n  - \"Presentation.ViewModel\"\n  - \"app/home/Home-View_Model.kt\"\n  - \"No\"\n"
        // A key is plain unless YAML could read it as something else.
        yaml shouldContain "\nk0: \"ViewModel\"\n"
        yaml shouldContain "\n\"No\": \"a key is text too\"\n\"a b\": \"a key with a space\"\n"
        yaml shouldNotContain "\u2028"
    }

    "YAML と JSON は、数値・空の入れ物・入れ子のリストを同じ値に書く" {
        val nothing: String? = null
        val data = diffRecord {
            put("int", 12)
            put("whole", 3.0)
            put("fraction", 0.5)
            put("large", 1.0E10)
            put("small", 1.0E-5)
            put("flag", true)
            put("nothing", nothing)
            put("emptyRecord", diffRecord { })
            put("emptyItems", emptyList())
            put("nested", listOf(DiffData.Items(listOf(DiffData.Integer(1), DiffData.Text("no"))), DiffData.Items(emptyList())))
            put("records", listOf(diffRecord { }, diffRecord { put("a", 1) }))
        }

        // No exponent: YAML 1.1 readers take "1.0E10" for text.
        data.renderJson() shouldContain "\"large\": 10000000000.0,"
        data.renderJson() shouldContain "\"small\": 0.000010,"
        data.renderYaml() shouldContain "whole: 3.0\nfraction: 0.5\nlarge: 10000000000.0\n"
        data.renderYaml() shouldContain "emptyRecord: {}\nemptyItems: []\nnested:\n  - [1, \"no\"]\n  - []\nrecords:\n  - {}\n  - a: 1\n"
        parseYaml(data.renderYaml()) shouldBe parseJson(data.renderJson())
        parseJson(data.renderJson()).at("whole") shouldBe 3.0
    }

    "JSON の書き出し先に書けなければ、その場所と別の出力先の渡し方を言って失敗する" {
        withDataRepository { repo ->
            repo.commit("initial")
            repo.write("blocker", "not a directory\n")
            val output = repo.dir.resolve("blocker/diff-report.json").path
            val failure = arch.process(
                DiffReport,
                DiffReport.Args(markdown = false, html = false, yaml = false, jsonOutputFile = output),
                RealFileSystem(repo.dir),
            ).exceptionOrNull()
            (failure as? KatachiDiffReportIoException)?.outputFile shouldBe output
            failure?.message.orEmpty() shouldContain "--arg jsonOutputFile="
        }
    }

    "無限大や NaN の重みは、JSON に書けない score になる前に失敗する" {
        withDataRepository { repo ->
            repo.commit("initial")
            for (weight in listOf("Infinity", "NaN")) {
                withClue(weight) {
                    val failure = arch.process(
                        DiffReport,
                        DiffReport.Args(weights = listOf("Root=$weight"), markdownOutputFile = repo.dir.resolve("out/diff-report.md").path),
                        RealFileSystem(repo.dir),
                    ).exceptionOrNull()
                    (failure is KatachiInvalidDiffWeightException) shouldBe true
                }
            }
            val infinite = architecture {
                files = wholeTree()
                "Root".role {
                    diffWeight = Double.POSITIVE_INFINITY
                    layout { "gradlew".file() }
                }
            }
            val failure = infinite.process(
                DiffReport,
                DiffReport.Args(markdownOutputFile = repo.dir.resolve("out/diff-report.md").path),
                RealFileSystem(repo.dir),
            ).exceptionOrNull()
            (failure as? KatachiInvalidDefinitionDiffWeightException)?.qualifiedName shouldBe "Root"
        }
    }
})
