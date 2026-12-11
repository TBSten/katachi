package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.CaptureMismatch
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.DeclarationSite

private fun List<Violation>.mismatchSite(): DeclarationSite = filterIsInstance<CaptureMismatch>().single().declaredAt

/** The lines under `How to fix:` of the report, without their indent. */
private fun List<Violation>.howToFix(): List<String> =
    report().lines().dropWhile { it.trim() != "How to fix:" }.drop(1).map { it.trim() }

/** The capture mismatch report's suggestion to move a file into its package's directory. */
class CaptureMismatchPackageMoveSpec : FreeSpec({
    "package のディレクトリへ移す案" - {
        "変換で説明できない食い違いは、今までどおり移す案になる" {
            val tree = repositoryOf { "feature/home/api/src/main/kotlin/com/example/feature/settings/api" { "HomeApi.kt"() } }
            val violations = featureApi { capture("feature") }.validate(tree)
            val site = violations.mismatchSite()

            violations.howToFix() shouldBe listOf(
                "- Move it so that every level named feature reads \"home\":",
                "feature/home/api/src/main/kotlin/com/example/feature/home/api/HomeApi.kt",
                "- Delete it if it is not needed",
                "- If the two levels may differ, give them different names in the layout at $site",
            )
        }

        "変換で説明できなくても、Kotlin の package にならない名前へは移す案を出さない" {
            val tree = repositoryOf { "feature/user-profile/api/src/main/kotlin/com/example/feature/profile/api" { "UserProfileApi.kt"() } }
            val violations = featureApi { capture("feature") }.validate(tree)
            val site = violations.mismatchSite()

            violations.howToFix() shouldBe listOf(
                "- Delete it if it is not needed",
                "- If the two levels may differ, give them different names in the layout at $site",
            )
        }

        "src/main/java の下も package のディレクトリとして見る" {
            val tree = repositoryOf { "feature/user-profile/api/src/main/java/com/example/feature/profile/api" { "UserProfileApi.kt"() } }
            val violations = featureApi(sourceRoot = "java") { capture("feature") }.validate(tree)
            val site = violations.mismatchSite()

            violations.howToFix() shouldBe listOf(
                "- Delete it if it is not needed",
                "- If the two levels may differ, give them different names in the layout at $site",
            )
        }
    }
})
