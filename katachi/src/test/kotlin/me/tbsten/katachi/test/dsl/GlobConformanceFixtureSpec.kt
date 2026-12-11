package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.ints.shouldBeInRange
import java.io.File
import kotlinx.serialization.builtins.ListSerializer
import me.tbsten.katachi.dsl.internal.Glob
import me.tbsten.katachi.template.internal.encodeToJson

/*
 * The glob cases the IDE plugin's port of `Glob` is checked against
 * (`katachi-intellij-plugin/src/test/resources/contract/glob/glob-cases.json`, read by its
 * `KatachiGlobConformanceTest`). Each row is a pattern and a path with katachi's own answer, or a
 * pattern katachi refuses to compile. A change to `Glob`'s grammar changes the rows, which fails
 * this spec until the fixture is regenerated -- and then fails the plugin until its port agrees.
 */

private const val UPDATE_ENV: String = "KATACHI_UPDATE_IDE_PLUGIN_FIXTURES"

/** Relative to `katachi/`, the working directory of `:katachi:test`. */
private const val FIXTURE: String = "../katachi-intellij-plugin/src/test/resources/contract/glob/glob-cases.json"

private const val UPDATE_COMMAND: String =
    "$UPDATE_ENV=true ./gradlew :katachi:test --tests '*GlobConformanceFixtureSpec*' --rerun"

class GlobConformanceFixtureSpec : FreeSpec({
    "glob-cases.json がいまの Glob の答えと一字一句同じ" {
        val cases = globCases()
        cases.size shouldBeInRange 250..400
        val json = encodeToJson(ListSerializer(GlobCaseJson.serializer()), cases)
        val fixture = File(FIXTURE)
        val checkedIn = if (fixture.isFile) fixture.readText() else null
        if (System.getenv(UPDATE_ENV) == "true") {
            fixture.parentFile.mkdirs()
            fixture.writeText(json)
        } else if (checkedIn != json) {
            val state = if (checkedIn == null) "is missing" else "is out of date"
            throw AssertionError(
                "The IDE plugin's fixture ${fixture.absoluteFile.normalize()} $state: it no longer matches what Glob answers.\n" +
                    "If the change is intended, update it from the repository root with\n" +
                    "  $UPDATE_COMMAND\n" +
                    "and run the IDE plugin's KatachiGlobConformanceTest against it.",
            )
        }
    }
})
