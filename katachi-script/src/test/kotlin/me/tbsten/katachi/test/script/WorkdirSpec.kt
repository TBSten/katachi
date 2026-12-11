package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.setPosixFilePermissions
import kotlin.io.path.writeText

/** Finding the working directory: an invalid KATACHI_WORKDIR, two working directories, and directories it cannot open. */
class WorkdirSpec : FreeSpec({
    "KATACHI_WORKDIR が作業用ディレクトリを指していないと" - {
        "lint は黙って作業用ディレクトリ無しで進まず、値を出して止まる" {
            val project = projectWithTwoWorkdirs()
            val missing = project.resolve("no-such-workdir")
            val env = mapOf("PATH" to System.getenv("PATH"), "KATACHI_WORKDIR" to missing.toString())

            val run = runWithDefinition(project, listOf("lint"), env)

            run.status shouldBe 1
            run.err shouldContain "KATACHI_WORKDIR（${missing}）は作業用ディレクトリではありません"
        }

        "doctor は止まらず、警告する" {
            val project = projectWithTwoWorkdirs()
            val env = mapOf("PATH" to System.getenv("PATH"), "KATACHI_WORKDIR" to project.resolve("no-such-workdir").toString())

            val run = runWithDefinition(project, listOf("doctor"), env)

            run.status shouldBe 0
            run.err shouldContain "は作業用ディレクトリではありません"
        }
    }

    "作業用ディレクトリが 2 つあると" - {
        "lint は黙って既定値に戻らず、候補を並べて止まる" {
            val project = projectWithTwoWorkdirs()

            val run = runWithDefinition(project, listOf("lint"), mapOf("PATH" to System.getenv("PATH")))

            run.status shouldBe 1
            run.err shouldContain "作業用ディレクトリ（check-list.html と tmp/ のあるディレクトリ）が 2 つ以上あり"
            run.err shouldContain project.resolve(".local/install-katachi").toString()
            run.err shouldContain project.resolve(".local/install-katachi-old").toString()
            run.err shouldContain "KATACHI_WORKDIR"
        }

        "scaffold も止まる（moduleDir を既定値で作らない）" {
            val project = projectWithTwoWorkdirs()

            val run = runWithDefinition(project, listOf("scaffold", "--package", "com.example"))

            run.status shouldBe 1
            run.err shouldContain "KATACHI_WORKDIR"
            project.resolve("architecture-test").exists() shouldBe false
        }

        "KATACHI_WORKDIR で選べば、そちらを使う" {
            val project = projectWithTwoWorkdirs()
            val env = mapOf("PATH" to System.getenv("PATH"), "KATACHI_WORKDIR" to project.resolve(".local/install-katachi").toString())

            val run = runCapturing(project, listOf("lint"), env, gradle = FakeGradle(moduleDir = "static-analysis/katachi"))

            run.status shouldBe 0
            run.err shouldNotContain "2 つ以上"
        }

        "どちらも同じ言語なら、止まるときのメッセージもその言語で出す" {
            val project = projectWithTwoWorkdirs(lang = "en")

            val run = runWithDefinition(project, listOf("lint"), mapOf("PATH" to System.getenv("PATH")))

            run.status shouldBe 1
            run.err shouldContain "There are two or more working directories"
        }

        "doctor は止まらず、2 つあることを警告する" {
            val project = projectWithTwoWorkdirs()

            val run = runWithDefinition(project, listOf("doctor"))

            run.status shouldBe 0
            run.err shouldContain "2 つ以上あり"
        }

        "--help は止まらない" {
            val project = projectWithTwoWorkdirs()

            runWithDefinition(project, listOf("--help")).status shouldBe 0
        }
    }

    // root opens every directory, so there the locked one would not be locked and the case would prove nothing.
    "下に開けないディレクトリがあっても、--version も doctor も止まらず、作業用ディレクトリも見つける"
        .config(enabledIf = { System.getProperty("user.name") != "root" }) {
            val project = projectWithWorkdir("""{"meta": {}, "steps": []}""")
            definitionProject(project, withDefinition = true)
            val locked = project.resolve("someone-else").createDirectories()
            locked.setPosixFilePermissions(PosixFilePermissions.fromString("---------"))
            try {
                runWithDefinition(project, listOf("--version")).status shouldBe 0
                runWithDefinition(project, listOf("doctor")).err shouldNotContain "Exception"

                val lint = runWithDefinition(project, listOf("lint"), mapOf("PATH" to System.getenv("PATH")))

                lint.status shouldBe 0
                lint.err shouldNotContain "定義のディレクトリがありません"
            } finally {
                locked.setPosixFilePermissions(PosixFilePermissions.fromString("rwx------"))
            }
        }

    // root reads every file, so there the locked check list would not be locked and the case would prove nothing.
    "下に読めない check-list.html（tmp/ 付き）があっても、--version も --help も lint も止まらず、読める作業用ディレクトリを使う（KATACHI-420）"
        .config(enabledIf = { System.getProperty("user.name") != "root" }) {
            val project = projectWithWorkdir("""{"meta": {}, "steps": []}""")
            definitionProject(project, withDefinition = true)
            val other = project.resolve("someone-else/.local/install-katachi")
            other.resolve("tmp").createDirectories()
            val locked = other.resolve("check-list.html")
            locked.writeText(checkListHtml("""{"meta": {}, "steps": []}""", "en"))
            locked.setPosixFilePermissions(PosixFilePermissions.fromString("---------"))
            try {
                runWithDefinition(project, listOf("--version")).status shouldBe 0
                val help = runWithDefinition(project, listOf("--help"))
                help.status shouldBe 0
                help.err shouldNotContain "Exception"
                help.err shouldContain "読めない check-list.html は、作業用ディレクトリとして使いません"
                help.err shouldContain locked.toString()

                val lint = runWithDefinition(project, listOf("lint"), mapOf("PATH" to System.getenv("PATH")))

                lint.status shouldBe 0
                lint.err shouldNotContain "2 つ以上"
                lint.err.split("読めない check-list.html").size shouldBe 2
                lint.out shouldContain "定義: file://${project.resolve("architecture-test/src/test/kotlin")}"
            } finally {
                locked.setPosixFilePermissions(PosixFilePermissions.fromString("rw-------"))
            }
        }

    "KATACHI_WORKDIR の check-list.html が読めないと、作業用ディレクトリではないと言って止まる（KATACHI-420）"
        .config(enabledIf = { System.getProperty("user.name") != "root" }) {
            val project = projectWithWorkdir("""{"meta": {}, "steps": []}""")
            definitionProject(project, withDefinition = true)
            val workdir = project.resolve(".local/install-katachi")
            val locked = workdir.resolve("check-list.html")
            locked.setPosixFilePermissions(PosixFilePermissions.fromString("---------"))
            try {
                val env = mapOf("PATH" to System.getenv("PATH"), "KATACHI_WORKDIR" to workdir.toString())

                val run = runWithDefinition(project, listOf("lint"), env)

                run.status shouldBe 1
                run.err shouldNotContain "Exception"
                run.err shouldContain "は作業用ディレクトリではありません"
            } finally {
                locked.setPosixFilePermissions(PosixFilePermissions.fromString("rw-------"))
            }
        }
})
