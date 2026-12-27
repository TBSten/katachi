package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.KatachiStrayCaptureTokenException
import me.tbsten.katachi.dsl.KatachiTemplateOnSymlinkException
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.dsl.symlink
import me.tbsten.katachi.dsl.template

private fun List<LayoutEntry>.files(): List<LayoutEntry> = filter { it.kind == LayoutEntryKind.File }

/** `"...".symlink()`: the declaration alone. What the check does with it is in `SymlinkCheckSpec`. */
class LayoutSymlinkSpec : FreeSpec({
    "symlink() は、リンクと印の付いた 1 つのファイルを宣言する" {
        val entry = layoutOf { ".claude" / "skills" / "katachi".symlink(to = "skills/katachi") }.files().single()

        entry.path shouldBe ".claude/skills/katachi"
        entry.required shouldBe true
        entry.symlink?.target shouldBe "skills/katachi"
        entry.declaredAt.fileName shouldBe "LayoutSymlinkSpec.kt"
    }

    "to を省くと、行き先を問わないリンクになる" {
        val entry = layoutOf { "CLAUDE.md".symlink() }.files().single()

        (entry.symlink != null) shouldBe true
        entry.symlink?.target shouldBe null
    }

    "file() の宣言にはリンクの印が付かない" {
        layoutOf { "CLAUDE.md".file() }.files().single().symlink shouldBe null
    }

    "optional() とワイルドカードは file() と同じに効く" {
        layoutOf {
            "CLAUDE.md".symlink().optional()
            "skills" / "*".symlink()
        }.files().map { it.path to it.required } shouldContainExactly listOf("CLAUDE.md" to false, "skills/*" to false)
    }

    "同じパスを 2 回書いたとき" - {
        "同じ書き方なら 1 つにまとまる" {
            layoutOf {
                "CLAUDE.md".symlink(to = "AGENTS.md")
                "CLAUDE.md".symlink(to = "AGENTS.md")
            }.files().size shouldBe 1
        }

        "file() と symlink()、to の違う symlink() は、どちらの宣言も残る" {
            layoutOf {
                "CLAUDE.md".file()
                "CLAUDE.md".symlink(to = "AGENTS.md")
                "CLAUDE.md".symlink(to = "docs/AGENTS.md")
            }.files().map { it.symlink?.target } shouldContainExactly listOf(null, "AGENTS.md", "docs/AGENTS.md")
        }
    }

    "書けないもの" - {
        "to に capture() を書くと KatachiStrayCaptureTokenException" {
            val thrown = shouldThrow<KatachiStrayCaptureTokenException> {
                layoutOf { ".claude" / capture("name").symlink(to = "skills/${capture("name")}") }
            }

            thrown.where shouldBe "the target of a symlink()"
            thrown.declaredAt.fileName shouldBe "LayoutSymlinkSpec.kt"
        }

        ".template { } を付けると KatachiTemplateOnSymlinkException" {
            val thrown = shouldThrow<KatachiTemplateOnSymlinkException> {
                layoutOf { "CLAUDE.md".symlink(to = "AGENTS.md").template { "" } }
            }

            thrown.role shouldBe "group.Role"
            thrown.path shouldBe "CLAUDE.md"
            thrown.message shouldContain "\"CLAUDE.md\" of role \"group.Role\", which is declared with symlink()."
        }
    }
})
