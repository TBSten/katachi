package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import me.tbsten.katachi.check.UncheckedDirectory
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.KatachiUnresolvableModulePatternException
import me.tbsten.katachi.test.dsl.files.failingToExistAt

/** The exceptions module discovery may catch. */
class ModuleDiscoveryCaughtExceptionSpec : FreeSpec({
    "握ってよい例外" - {
        "KatachiInternalException は UncheckedDirectory になる" {
            namedDefinition
                .validate(
                    namedTree.failingToExistAt(homeSettingsFile) {
                        KatachiUnresolvableModulePatternException(":app")
                    },
                )
                .labels() shouldContain "[UncheckedDirectory] feature/home"
        }
    }
})
