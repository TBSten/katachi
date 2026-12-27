package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.symlink
import me.tbsten.katachi.test.dsl.files.FakeFileSystemScope

private val definition = layoutArchitecture("agent", "SkillLink") {
    ".claude" / "skills" / "katachi".symlink(to = "skills/katachi")
}
private val site = definition.flattenLayout().single { it.symlink != null }.declaredAt

private fun reportOf(tree: FakeFileSystemScope.() -> Unit): String =
    definition.validate(repositoryOf(block = tree)).report(projectRoot = FsPath.of("/repo")).substringAfter("\n\n")

/** The blocks of `symlink()`, pinned line for line the way [ViolationReportSpec] pins the others. */
class SymlinkReportSpec : FreeSpec({
    "ただのファイル" {
        reportOf { ".claude/skills" { "katachi"() } } shouldBe """
            [SymlinkMismatch] file:///repo/.claude/skills/katachi
              Role agent.SkillLink declares a symbolic link here, but this is a plain file.
              Expected target: file:///repo/skills/katachi
              Declared at: $site

              How to fix:
                - Replace it with a symbolic link whose target is ../../skills/katachi
                - If git wrote it in place of the link (on Windows, unless core.symlinks is true), run `git config core.symlinks true` and check it out again
                - If it need not be a link, write file() in place of symlink() at $site
        """.trimIndent()
    }

    "ディレクトリ" {
        reportOf { ".claude/skills/katachi" { "SKILL.md"() } } shouldBe """
            [SymlinkMismatch] file:///repo/.claude/skills/katachi
              Role agent.SkillLink declares a symbolic link here, but this is a directory.
              Expected target: file:///repo/skills/katachi
              Declared at: $site

              How to fix:
                - Replace it with a symbolic link whose target is ../../skills/katachi
                - If it need not be a link, declare what belongs in the directory in place of symlink() at $site
        """.trimIndent()
    }

    "先に何も無いリンク" {
        reportOf { ".claude/skills" { "katachi" linkTo "../../skills/katachi" } } shouldBe """
            [SymlinkMismatch] file:///repo/.claude/skills/katachi
              Role agent.SkillLink declares a symbolic link here, but nothing exists where the link points.
              Points to: file:///repo/skills/katachi
              Declared at: $site

              How to fix:
                - Restore what the link points to
                - If that has moved, point the link to the new place, and write the new place in symlink(to = ...) at $site
                - Delete the link if it is not needed
        """.trimIndent()
    }

    "別の所を指すリンク" {
        reportOf { ".claude/skills" { "katachi" linkTo "../../skills/old" } } shouldBe """
            [SymlinkMismatch] file:///repo/.claude/skills/katachi
              Role agent.SkillLink declares a symbolic link here, but the link points to another place.
              Points to: file:///repo/skills/old
              Expected target: file:///repo/skills/katachi
              Declared at: $site

              How to fix:
                - Replace it with a symbolic link whose target is ../../skills/katachi
                - If it points to the right place, write symlink(to = "skills/old") at $site
        """.trimIndent()
    }

    "まだ無いリンク" {
        reportOf { } shouldBe """
            [MissingFile] file:///repo/.claude/skills/katachi
              No symbolic link has been created yet for role agent.SkillLink.
              Expected target: file:///repo/skills/katachi
              Declared at: $site

              How to fix:
                - Create a symbolic link whose target is ../../skills/katachi
                - If it is no longer needed, remove the declaration at $site
        """.trimIndent()
    }
})
