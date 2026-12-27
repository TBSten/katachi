package me.tbsten.katachi.test.check

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.SymlinkMismatch
import me.tbsten.katachi.check.SymlinkMismatchFound
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.LayoutScope
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.dsl.symlink
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.test.dsl.files.FakeFileSystem
import me.tbsten.katachi.test.dsl.files.FakeFileSystemScope

/** A repository holding what a link may point to, and whatever [links] adds. */
private fun treeWith(links: FakeFileSystemScope.() -> Unit): FakeFileSystem = repositoryOf {
    "AGENTS.md"()
    "skills/katachi" { "SKILL.md"() }
    links()
}

private fun FakeFileSystem.violationsOf(block: LayoutScope.() -> Unit): List<Violation> =
    layoutArchitecture {
        "AGENTS.md".file()
        "skills" / "katachi" / "SKILL.md".file()
        block()
    }.validate(this)

private fun List<Violation>.found(): SymlinkMismatchFound = filterIsInstance<SymlinkMismatch>().single().found

class SymlinkCheckSpec : FreeSpec({
    "宣言どおりのリンクは緑" - {
        val spellings = mapOf(
            "リンクと同じディレクトリの隣を指す" to treeWith { "CLAUDE.md" linkTo "AGENTS.md" },
            "./ の付いた書き方" to treeWith { "CLAUDE.md" linkTo "./AGENTS.md" },
            "絶対パス" to treeWith { "CLAUDE.md" linkTo "/repo/AGENTS.md" },
        )
        for ((name, tree) in spellings) {
            name { tree.violationsOf { "CLAUDE.md".symlink(to = "AGENTS.md") }.shouldBeEmpty() }
        }

        "to はプロジェクトルートから書く。リンクが深い所にあっても同じ" {
            treeWith { ".claude/skills" { "katachi" linkTo "../../skills/katachi" } }
                .violationsOf { ".claude" / "skills" / "katachi".symlink(to = "skills/katachi") }
                .shouldBeEmpty()
        }

        "to を省くと、行き先はどこでもよい" {
            treeWith { "CLAUDE.md" linkTo "skills/katachi/SKILL.md" }.violationsOf { "CLAUDE.md".symlink() }.shouldBeEmpty()
        }

        "file() は今までどおりリンクも通す" {
            treeWith { "CLAUDE.md" linkTo "AGENTS.md" }.violationsOf { "CLAUDE.md".file() }.shouldBeEmpty()
        }
    }

    "リンクでないもの・違うリンクは SymlinkMismatch" - {
        "ただのファイル" {
            val violations = treeWith { "CLAUDE.md"() }.violationsOf { "CLAUDE.md".symlink(to = "AGENTS.md") }

            violations.labels() shouldContainExactly listOf("[SymlinkMismatch] CLAUDE.md")
            violations.found() shouldBe SymlinkMismatchFound.PlainFile
        }

        "ディレクトリ（中身は検査せず、MissingFile とも二重に言わない）" {
            val violations = treeWith { ".claude/skills/katachi" { "SKILL.md"() } }
                .violationsOf { ".claude" / "skills" / "katachi".symlink(to = "skills/katachi") }

            violations.labels() shouldContainExactly listOf("[SymlinkMismatch] .claude/skills/katachi")
            violations.found() shouldBe SymlinkMismatchFound.Directory
        }

        "先に何も無いリンク（to を省いても）" {
            for (to in listOf("GONE.md", null)) withClue("to = $to") {
                val violations = treeWith { "CLAUDE.md" linkTo "GONE.md" }.violationsOf { "CLAUDE.md".symlink(to) }

                violations.labels() shouldContainExactly listOf("[SymlinkMismatch] CLAUDE.md")
                violations.found() shouldBe SymlinkMismatchFound.BrokenLink
            }
        }

        "別の所を指すリンク。行き先はプロジェクトルートからのパスで、外なら絶対パスで分かる" {
            for ((text, actual) in mapOf("skills/katachi" to "skills/katachi", "../else" to "/else", "." to ".")) withClue(text) {
                val violation = treeWith { "CLAUDE.md" linkTo text }
                    .violationsOf { "CLAUDE.md".symlink(to = "AGENTS.md") }
                    .filterIsInstance<SymlinkMismatch>().single()

                violation.found shouldBe SymlinkMismatchFound.OtherTarget
                violation.expectedTarget shouldBe "AGENTS.md"
                violation.actualTarget shouldBe actual
            }
        }

        "まだ無いリンクは MissingFile。optional() なら何も言わない" {
            treeWith { }.violationsOf { "CLAUDE.md".symlink() }.labels() shouldContainExactly listOf("[MissingFile] CLAUDE.md")
            treeWith { }.violationsOf { "CLAUDE.md".symlink().optional() }.shouldBeEmpty()
        }
    }

    "ほかの宣言と重なるとき" - {
        "ワイルドカードの無い symlink() は、anyFile() が許すコピーも見逃さない（optional() でも）" {
            for (optional in listOf(false, true)) withClue("optional = $optional") {
                treeWith { "docs" { "CLAUDE.md"() } }.violationsOf {
                    "docs" { anyFile() }
                    "docs" / "CLAUDE.md".symlink().also { if (optional) it.optional() }
                }.labels() shouldContainExactly listOf("[SymlinkMismatch] docs/CLAUDE.md")
            }
        }

        "同じパスに、中を宣言した別の行があっても、リンクの代わりのディレクトリを見逃さない" {
            treeWith { ".claude/skills/katachi" { "SKILL.md"() } }.violationsOf {
                ".claude" / "skills" / "katachi" / "SKILL.md".file()
                ".claude" / "skills" / "katachi".symlink()
            }.labels() shouldContainExactly listOf("[SymlinkMismatch] .claude/skills/katachi")
        }

        "ワイルドカードの symlink() は、別の行が許すファイルには何も言わない" {
            val tree = treeWith { ".claude/skills" { "README.md"(); "katachi" linkTo "../../skills/katachi"; "stray"() } }

            tree.violationsOf {
                ".claude" / "skills" / "*".symlink()
                ".claude" / "skills" / "README.md".file()
            }.labels() shouldContainExactly listOf("[SymlinkMismatch] .claude/skills/stray")
        }

        "1 つのパスの報告は、満たさない宣言がいくつあっても 1 件" {
            treeWith { "CLAUDE.md"() }.violationsOf {
                "CLAUDE.md".symlink(to = "AGENTS.md")
                "CLAUDE.md".symlink()
            }.labels() shouldContainExactly listOf("[SymlinkMismatch] CLAUDE.md")
        }
    }

    "リンクかどうかを答えられないファイルシステムでは、file() と同じに読む" {
        val tree = repositoryOf { "CLAUDE.md"() }
        val withoutLinks = object : KatachiFileSystem by tree {}

        layoutArchitecture { "CLAUDE.md".symlink(to = "AGENTS.md") }.validate(withoutLinks).shouldBeEmpty()
    }

    "行き場の無いファイルに、リンクを宣言した場所を移動先として勧めない" {
        treeWith { ".claude" { "stray.md"() } }.violationsOf {
            ".claude" / "skills" / "*".symlink()
            ".claude" / "rules" / "*.md".file()
        }.filterIsInstance<UnexpectedFile>().single().nearby.map { it.directory } shouldContainExactly listOf(".claude/rules")
    }

    "filesOf は、宣言どおりのリンクだけを Role のファイルに数える" {
        val architecture = layoutArchitecture { "links" / "*".symlink(); "AGENTS.md".file() }
        val tree = repositoryOf {
            "AGENTS.md"()
            "links" { "good" linkTo "../AGENTS.md"; "copy"() }
        }

        architecture.process(tree) { it.filesOf(it.roles.single()) } shouldContainExactly listOf("AGENTS.md", "links/good")
    }
})
