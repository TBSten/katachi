package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.gitTracked
import me.tbsten.katachi.dsl.symlink

private fun Path.git(vararg args: String) {
    val exitCode = ProcessBuilder("git", *args).directory(toFile())
        .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor()
    if (exitCode != 0) throw AssertionError("git ${args.joinToString(" ")} exited with $exitCode")
}

/** `symlink()` against links on the real disk, read through the `gitTracked()` view a user has by default. */
class SymlinkOnDiskSpec : FreeSpec({
    val definition = architecture {
        files = gitTracked()
        "agent".group {
            "Skill".role {
                layout {
                    "settings.gradle.kts".file()
                    "skills" / "katachi" / "SKILL.md".file()
                    ".claude" / "skills" / "katachi".symlink(to = "skills/katachi")
                }
            }
        }
    }
    val root = createTempDirectory("katachi-symlink")
    root.git("init")
    root.resolve("settings.gradle.kts").writeText("")
    root.resolve("skills/katachi").createDirectories().resolve("SKILL.md").writeText("")
    val link = root.resolve(".claude/skills").createDirectories().resolve("katachi")
    afterSpec { root.toFile().deleteRecursively() }

    fun violations() = definition.validate(RealFileSystem(root.toFile())).labels()

    "リンクなら緑、ただのファイル・ディレクトリ・リンク切れ・無しは報告する" {
        Files.createSymbolicLink(link, Path.of("../../skills/katachi"))
        violations().shouldBeEmpty()

        Files.delete(link)
        violations() shouldContainExactly listOf("[MissingFile] .claude/skills/katachi")

        link.writeText("../../skills/katachi")
        violations() shouldContainExactly listOf("[SymlinkMismatch] .claude/skills/katachi")

        Files.delete(link)
        link.createDirectories().resolve("SKILL.md").writeText("")
        violations() shouldContainExactly listOf("[SymlinkMismatch] .claude/skills/katachi")

        link.toFile().deleteRecursively()
        Files.createSymbolicLink(link, Path.of("../../skills/gone"))
        violations() shouldContainExactly listOf("[SymlinkMismatch] .claude/skills/katachi")
    }
})
