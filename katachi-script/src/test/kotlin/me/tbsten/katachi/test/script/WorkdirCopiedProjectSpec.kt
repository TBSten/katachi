package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.io.path.createTempDirectory

/** Finding the working directory from a project copied together with it (KATACHI-420). */
class WorkdirCopiedProjectSpec : FreeSpec({
    "作業用ディレクトリごと写したプロジェクトから（KATACHI-420）" - {
        "lint は記録した元のプロジェクトではなく写しの定義を読み、そう警告する" {
            val original = createTempDirectory("katachi-original-")
            projectRecording(original, recordedRoot = original)
            val copy = createTempDirectory("katachi-copy-")
            projectRecording(copy, recordedRoot = original)

            val run = runWithDefinition(copy, listOf("lint"), mapOf("PATH" to System.getenv("PATH")))

            run.status shouldBe 0
            run.err shouldContain "プロジェクトを作業用ディレクトリごと写したか、移したようです。作業用ディレクトリのある file://$copy を検査します。"
            run.err.split("写したか、移したようです").size shouldBe 2
            run.out shouldContain "定義: file://${copy.resolve("architecture-test/src/test/kotlin")}"
        }

        "meta.workdir があれば、写しの外（上）から実行しても写しのプロジェクトを読む" {
            val original = createTempDirectory("katachi-original-")
            projectRecording(original, recordedRoot = original, recordedWorkdir = ".local/install-katachi")
            val parent = createTempDirectory("katachi-copies-")
            val copy = parent.resolve("copy")
            projectRecording(copy, recordedRoot = original, recordedWorkdir = ".local/install-katachi")

            val run = runWithDefinition(parent, listOf("lint"), mapOf("PATH" to System.getenv("PATH")))

            run.status shouldBe 0
            // Found by walking from the working directory, so the path is the real one (/private/var/... on macOS).
            run.out shouldContain "定義: file://${copy.toRealPath().resolve("architecture-test/src/test/kotlin")}"
        }

        "meta.workdir があれば、元のプロジェクトの中に写しても写しを読む" {
            val original = createTempDirectory("katachi-original-")
            projectRecording(original, recordedRoot = original, recordedWorkdir = ".local/install-katachi")
            val copy = original.resolve("copies/copy")
            projectRecording(copy, recordedRoot = original, recordedWorkdir = ".local/install-katachi")

            val run = runWithDefinition(copy, listOf("lint"), mapOf("PATH" to System.getenv("PATH")))

            run.status shouldBe 0
            run.out shouldContain "定義: file://${copy.toRealPath().resolve("architecture-test/src/test/kotlin")}"
        }

        "記録した元のプロジェクトがもう無くても（移した）、作業用ディレクトリのあるプロジェクトを読む" {
            val moved = createTempDirectory("katachi-moved-")
            projectRecording(moved, recordedRoot = moved.resolveSibling(moved.fileName.toString() + "-before-move"))

            val run = runWithDefinition(moved, listOf("lint"), mapOf("PATH" to System.getenv("PATH")))

            run.status shouldBe 0
            run.out shouldContain "定義: file://${moved.resolve("architecture-test/src/test/kotlin")}"
            run.err shouldContain "写したか、移したようです"
        }

        "lint も写しの定義を読む" {
            val original = createTempDirectory("katachi-original-")
            projectRecording(original, recordedRoot = original, withDefinition = false)
            val copy = createTempDirectory("katachi-copy-")
            projectRecording(copy, recordedRoot = original)

            val run = runWithDefinition(copy, listOf("lint"))

            run.status shouldBe 0
            run.err shouldNotContain "定義のディレクトリがありません"
            run.out shouldContain "定義: file://${copy.resolve("architecture-test/src/test/kotlin")}"
            run.out shouldContain "種類の違うファイルを1つの Role に抱えていそうなものが 1 件あります（1 件を走査）。"
            run.err shouldContain "写したか、移したようです"
        }

        "元のプロジェクトの上から実行しても、作業用ディレクトリがそのプロジェクトの中なら記録したほうを読み、警告しない" {
            val parent = createTempDirectory("katachi-parent-")
            val project = parent.resolve("app")
            projectRecording(project, recordedRoot = project)

            val run = runWithDefinition(parent, listOf("lint"), mapOf("PATH" to System.getenv("PATH")))

            run.status shouldBe 0
            run.err shouldNotContain "写したか"
            run.out shouldContain "定義: file://${project.resolve("architecture-test/src/test/kotlin")}"
        }

        "KATACHI_WORKDIR で指した作業用ディレクトリは、プロジェクトの外にあっても記録したほうを読む" {
            val project = createTempDirectory("katachi-project-")
            definitionProject(project, withDefinition = true)
            val workdir = workdirWith("""{"meta": {"projectRoot": "$project"}, "steps": []}""")
            val env = mapOf("PATH" to System.getenv("PATH"), "KATACHI_WORKDIR" to workdir.toString())

            val run = runWithDefinition(createTempDirectory("katachi-elsewhere-"), listOf("lint"), env)

            run.status shouldBe 0
            run.out shouldContain "定義: file://${project.resolve("architecture-test/src/test/kotlin")}"
            run.err shouldNotContain "写したか"
        }
    }
})
