package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.io.path.readText
import me.tbsten.katachi.script.internal.COMMAND_SPECS
import me.tbsten.katachi.script.internal.Lang
import me.tbsten.katachi.script.internal.ScriptContext
import me.tbsten.katachi.script.internal.usage

/** The rows of the table in the katachi skill's setup README: (section ID, file relative to references/setup). */
private fun setupTableRows(): List<Pair<String, String>> {
    val readme = File("../skills/katachi/references/setup/README.md").readText()
    return Regex("""^\| ([0-9][-0-9A-D]*) \| [^|]+ \| \[(step[0-9]+/[^\]]+\.md)]""", RegexOption.MULTILINE).findAll(readme)
        .map { it.groupValues[1] to it.groupValues[2] }
        .toList()
}

/** What the usage text lists: every option of the spec, per subcommand, and the katachi skill's setup table (KATACHI-318, KATACHI-418). */
class UsageTextSpec : FreeSpec({
    "サブコマンドの --help は、そのコマンドの分だけを出す（KATACHI-418）" {
        val scaffold = runCapturing(createTempDirectory("katachi-script-"), listOf("scaffold", "--help"))
        scaffold.status shouldBe 0
        scaffold.out shouldStartWith "katachi scaffold --package"
        scaffold.out shouldContain "--test-framework"
        scaffold.out shouldNotContain "katachi doctor"
        scaffold.out shouldNotContain "katachi lint"
        scaffold.out shouldNotContain "katachi --version"

        val doctor = runCapturing(createTempDirectory("katachi-script-"), listOf("doctor", "--help"), env = mapOf("KATACHI_LANG" to "en"))
        doctor.out shouldStartWith "katachi doctor"
        doctor.out shouldContain "Checks the JDK"
        doctor.out shouldNotContain "--package"

        // the top-level --help still lists everything
        runCapturing(createTempDirectory("katachi-script-"), listOf("--help")).out.let {
            it shouldContain "katachi doctor"
            it shouldContain "katachi lint"
        }
    }

    "使い方には spec にあるオプションがすべて載っている（ja / en）" {
        for (lang in Lang.entries) {
            val context = ScriptContext(createTempDirectory("katachi-script-"), emptyMap(), {}, {}).also { it.lang = lang }
            val text = context.usage()
            // add lists the fields of each kind in `add <kind> --help`, which reads the same ADD_KINDS.
            val missing = COMMAND_SPECS.filter { it.name != "add" }
                .flatMap { spec -> (spec.options + spec.subcommands.flatMap { it.options }).map { spec.path.joinToString(" ") to it } }
                .filter { (command, option) ->
                    if (option.keyValue) {
                        !text.contains(option.name)
                    } else {
                        text.lines().none { it.contains("katachi $command") && it.contains(option.name) } && !text.contains("      ${option.name}")
                    }
                }
                .map { (command, option) -> command to option.name }
            missing.shouldBeEmpty()
        }
    }

    "katachi skill の setup の表は、どのファイルも載せ、各ファイルの見出しの ID と表の ID が合う（KATACHI-318）" {
        val setup = File("../skills/katachi/references/setup")
        val rows = setupTableRows()
        val listed = rows.map { it.second }.toSet()
        val onDisk = setup.walkTopDown().filter { it.isFile && it.parentFile != setup }.map { it.relativeTo(setup).path }.toSet()
        onDisk shouldBe listed
        for ((id, path) in rows) {
            setup.resolve(path).readLines().first().split(" ")[1].removeSuffix(".") shouldBe id
        }
    }
})
