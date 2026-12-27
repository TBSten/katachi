@file:OptIn(ExperimentalKatachiApi::class)

package com.example.testing

import com.example.api.controller
import com.example.domain.service
import com.example.forbiddenContents
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.json.jsonFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.json.jsonFileContent

fun DeclarationContainerScope.baselineFile() = "BaselineFile".role {
    title = "Baseline (ledger of held-back violations)"
    summary = "A ledger that records violations already present when katachi was introduced and holds them back without failing the test"
    description = """
        The file that `baseline()` in `ProjectArchitecture.kt` points at. Violations recorded here
        do not fail `:architecture-test:test`; only the count is shown, as "held back N
        violations". A new violation that is not recorded fails the test as before.

        This sample deliberately leaves three entries in as a demo of baseline:
        `service/LegacyHealthCheck.kt` (`[UnexpectedFile]`, since it is not `*Service.kt`),
        `service/LegacyStatusService.kt` (`internal`, so it violates the `ktFileContent`
        constraint of the Service role, which requires a `public` class) and `controller/health/LegacyStatusController.kt` (`[CaptureMismatch]`, since
        `controller/health/` may hold only `HealthController.kt`).

        Do not write it by hand. It is updated in one of two ways.

        - `./gradlew :architecture-test:test -Dkatachi.baseline.update=true` — rebuild it wholesale from the violations that exist now
        - `./gradlew :architecture-test:test -Dkatachi.baseline.prune=true` — remove only the entries whose violations have been fixed

        Once a violation is fixed, its entry fails the test with `[StaleBaselineEntry]`, as
        "holding back a violation that no longer exists". It keeps failing until prune removes the
        entry, so the number of held-back violations can only go down.
        On CI (environment variable `CI=true`), both update and prune are refused and only the
        comparison is made.
    """.trimIndent()
    forbiddenContents = """
        - Anything you want to allow permanently. That belongs not in the ledger but in the
          definition's `layout { }`, written as a role
        - Entries added by hand. They are overwritten by the next update
    """.trimIndent()
    example("katachi-baseline.json", "The list of held-back violations")
    layout {
        "katachi-baseline".jsonFile()
    }
    // The shape of the ledger, so that a hand edit that breaks it is noticed. Each key lists the
    // values it may hold, and nothing else may be there (deny by default).
    "A version and the held-back violations, grouped by the check that found them".jsonFileContent {
        required("version") { number() }
        required("checks") {
            obj {
                allow("*") {                       // one key per check, named after the check's class
                    array {
                        items {
                            obj {
                                required("rule") { string() }
                                required("path") { string() }
                                anythingElse { string() }   // role, constraint, declaration: what the check says about it
                            }
                        }
                    }
                }
            }
        }
    }
}
