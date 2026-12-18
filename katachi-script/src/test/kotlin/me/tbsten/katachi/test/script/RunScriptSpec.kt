package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import kotlin.io.path.createTempDirectory

/** Every subcommand runs in Kotlin; nothing is handed to katachi-install.sh any more (KATACHI-228 / 229). The version, removed commands, the language and the script name. */
class RunScriptSpec : FreeSpec({
    "--version は katachi-script の版を出す" {
        val run = runCapturing(createTempDirectory("katachi-script-"), listOf("--version"))
        run.status shouldBe 0
        run.out shouldStartWith "katachi "
    }

    "-v は --version と同じ版を出す" {
        val dir = createTempDirectory("katachi-script-")
        val short = runCapturing(dir, listOf("-v"))
        short.status shouldBe 0
        short.out shouldBe runCapturing(dir, listOf("--version")).out
    }

    "--help は katachi … の形の使い方を出し、sh のキットを名指ししない" {
        val run = runCapturing(createTempDirectory("katachi-script-"), listOf("--help"))
        run.status shouldBe 0
        run.out shouldContain "katachi scaffold --package"
        run.out shouldNotContain "katachi-install.sh"
        run.out shouldNotContain "sh <CLI>"
    }

    "--help は人が打つコマンドだけを並べる" {
        val run = runCapturing(createTempDirectory("katachi-script-"), listOf("--help"))
        run.out shouldContain "katachi doctor"
        run.out shouldContain "katachi lint"
        run.out shouldNotContain "katachi agent"
        run.out shouldNotContain "katachi init"
    }

    "消した検査のコマンドを打つと、gradlew を直接打つよう案内して止まる（KATACHI-429）" {
        for (args in listOf(
            listOf("agent"),
            listOf("agent", "--help"),
            listOf("agent", "test"),
            listOf("agent", "test", "--save", "x", "--", "-Dx=1"),
            listOf("agent", "compare-violations"),
            listOf("test"),
            listOf("compare-violations"),
        )) {
            val run = runCapturing(createTempDirectory("katachi-script-"), args)
            run.status shouldBe 1
            run.err shouldContain "は無くなりました。検査は ./gradlew <検査用モジュール>:test を直接実行します"
            run.err shouldContain "gh skill install TBSten/katachi katachi"
        }
    }

    "消したコマンドの名前は、打った形のまま案内に出す" {
        runCapturing(createTempDirectory("katachi-script-"), listOf("agent", "test")).err shouldContain "katachi agent test は無くなりました"
        runCapturing(createTempDirectory("katachi-script-"), listOf("agent")).err shouldContain "katachi agent は無くなりました"
        runCapturing(createTempDirectory("katachi-script-"), listOf("test")).err shouldContain "katachi test は無くなりました"
    }

    "katachi skill に置き換えたコマンドは agent の下にもない（KATACHI-329）" {
        for (command in listOf("init", "guide", "docs", "data", "add", "check", "uncheck", "warn", "verify", "summary", "preferences", "answers")) {
            val run = runCapturing(createTempDirectory("katachi-script-"), listOf("agent", command))
            run.status shouldBe 1
            run.err shouldContain "katachi agent $command は無くなりました"
            run.err shouldContain "gh skill install TBSten/katachi katachi"
            val top = runCapturing(createTempDirectory("katachi-script-"), listOf(command))
            top.status shouldBe 1
            top.err shouldContain "$command は無くなりました"
        }
    }

    "作業用ディレクトリのチェックリストの言語で答える" {
        val workdir = workdirWith("""{"meta": {}, "steps": []}""", lang = "en")
        val run = runCapturing(workdir, listOf("agent", "test"))
        run.status shouldBe 1
        run.err shouldContain "was removed. Run the check with ./gradlew <verification module>:test directly"
    }

    "サブコマンドの --help は値として読まずに使い方を出す" {
        for (command in listOf("lint", "doctor", "scaffold")) {
            val run = runCapturing(createTempDirectory("katachi-script-"), listOf(command, "--help"))
            run.status shouldBe 0
            run.out shouldContain "katachi $command"
        }
    }

    "知らないサブコマンドは止まる" {
        val run = runCapturing(createTempDirectory("katachi-script-"), listOf("nothing"))
        run.status shouldBe 2
        run.err shouldContain "[x] 知らないサブコマンドです: nothing"
    }

    "KATACHI_LANG は EN や en_US.UTF-8 でも読む。読めない値は警告して続ける（KATACHI-418）" {
        for (value in listOf("EN", "en_US.UTF-8", " en ")) {
            val run = runCapturing(createTempDirectory("katachi-script-"), listOf("nothing"), env = mapOf("KATACHI_LANG" to value))
            run.err shouldContain "Unknown subcommand: nothing"
            run.err shouldNotContain "KATACHI_LANG"
        }
        val ja = runCapturing(createTempDirectory("katachi-script-"), listOf("nothing"), env = mapOf("KATACHI_LANG" to "JA_JP"))
        ja.err shouldContain "知らないサブコマンドです: nothing"

        val bad = runCapturing(createTempDirectory("katachi-script-"), listOf("nothing"), env = mapOf("KATACHI_LANG" to "fr"))
        bad.status shouldBe 2
        bad.err shouldContain "KATACHI_LANG=fr は読めません"
        bad.err shouldContain "知らないサブコマンドです: nothing"

        val badEn = runCapturing(createTempDirectory("katachi-script-"), listOf("nothing"), env = mapOf("KATACHI_LANG" to "fr", "LANG" to "en_US.UTF-8"))
        badEn.err shouldContain "KATACHI_LANG=fr is not readable (use ja or en). Printing in en."
        badEn.err shouldContain "Unknown subcommand: nothing"
    }

    "名前が .katachi.kts で終わらない .kts は、名前の決まりを教える（KATACHI-418）" {
        val run = runCapturing(createTempDirectory("katachi-script-"), listOf("setup.kts"), env = mapOf("KATACHI_LANG" to "en"))
        run.status shouldBe 2
        run.err shouldContain "setup.kts cannot run as a script"
        run.err shouldContain ".katachi.kts"
        runCapturing(createTempDirectory("katachi-script-"), listOf("setup.kts")).err shouldContain "ファイル名は .katachi.kts で終わる"
    }
})
