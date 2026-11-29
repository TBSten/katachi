@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.util.Collections
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentCaptureUnavailableException
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentModifierException
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentUnknownCaptureException
import me.tbsten.katachi.konsist.declarations.internal.fileNameOf
import me.tbsten.katachi.konsist.declarations.ktFileContent

class KtFileContentEvaluationSpec : FreeSpec({
    "ファイルごとの評価" - {
        "fileName と captureValue に、そのファイルの値が入る" {
            val seen = Collections.synchronizedList(mutableListOf<String>())
            val violations = ktFileContentRun(
                "feature/home/HomeViewModel.kt" to ktFileContentEvaluationClassNamed("HomeViewModel"),
                "feature/home/Platform.android.kt" to ktFileContentEvaluationClassNamed("Platform"),
                "feature/settings/SettingsViewModel.kt" to ktFileContentEvaluationClassNamed("SettingsViewModel"),
                paths = { "feature" / capture("feature") / "*".ktFile() },
            ) {
                ktFileContent {
                    `package`("**")
                    seen += "$fileName ${captureValue("feature")}"
                    required(`class`, fileName)
                }
            }

            violations.shouldBeEmpty()
            // Read while the definition is built, then once more when the check starts: both with stand-ins.
            seen.take(2) shouldBe listOf("Sample <feature>", "Sample <feature>")
            seen.drop(2) shouldContainExactlyInAnyOrder listOf(
                "HomeViewModel home",
                "Platform home",
                "SettingsViewModel settings",
            )
        }

        "fileName はファイル名の最初の . より前" {
            fileNameOf("feature/home/Platform.android.kt") shouldBe "Platform"
            fileNameOf("GetUserUseCase.kt") shouldBe "GetUserUseCase"
        }

        "代わりの値でだけ落ちるブロックは、検査の始めでも落とさず、ファイルの値で評価する" {
            val violations = ktFileContentRun(
                "src/HomeScreenView.kt" to ktFileContentEvaluationClassNamed("View"),
                paths = { "src" / "*".ktFile() },
            ) {
                ktFileContent {
                    `package`("**")
                    allow(`class`, fileName.substring(10))
                }
            }

            violations.filterIsInstance<UncheckedFileConstraint>().shouldBeEmpty()
        }

        "ファイルの値で利用者のブロックが落ちれば、その例外で UncheckedFileConstraint" {
            val violations = ktFileContentRun(
                "src/HomeScreen.kt" to ktFileContentEvaluationClassNamed("HomeScreen"),
                paths = { "src" / "*".ktFile() },
            ) {
                ktFileContent {
                    `package`("**")
                    allow(`class`, fileName.substring(20))
                }
            }

            violations.singleUnchecked().cause.shouldBeInstanceOf<StringIndexOutOfBoundsException>()
        }

        "代わりの値では通り、本当のファイルでだけ誤る行は、そのファイルの検査で出る" {
            val violations = ktFileContentRun(
                "src/HomeScreen.kt" to ktFileContentEvaluationClassNamed("HomeScreen"),
                paths = { "src" / "*".ktFile() },
            ) {
                ktFileContent {
                    `package`("**")
                    if (fileName == "Sample") required(`class`, fileName) else required(data, `interface`, fileName)
                }
            }

            val unchecked = violations.singleUnchecked()
            unchecked.reason shouldBe UncheckedFileConstraintReason.Failed
            unchecked.cause.shouldBeInstanceOf<KatachiKtFileContentModifierException>().line shouldBe
                "data interface HomeScreen"
        }
    }

    "capture の名前" - {
        "役割のパスに無い名前は、検査の始めに UnknownCapture" {
            var site: DeclarationSite? = null
            val violations = ktFileContentRun(
                "feature/home/HomeScreen.kt" to ktFileContentEvaluationClassNamed("HomeScreen"),
                paths = { "feature" / capture("feature") / "*".ktFile() },
            ) {
                site = DeclarationSite.capture(); ktFileContent {
                    `package`("**")
                    allow(`class`, captureValue("featur") + "Screen")
                }
            }

            val unchecked = violations.singleUnchecked()
            unchecked.constraintName shouldBe "ktFileContent"
            unchecked.declaredAt shouldBe site
            val cause = unchecked.cause.shouldBeInstanceOf<KatachiKtFileContentUnknownCaptureException>()
            cause.name shouldBe "featur"
            cause.role shouldBe "Screen"
            cause.available shouldBe listOf("feature")
            cause.declaredAt shouldBe site
            cause.message shouldBe """
                captureValue("featur") in ktFileContent { } at $site names no capture of role Screen.
                The role's layout captures: feature.
                Use one of those names, or add capture("featur") to the layout path.
            """.trimIndent()
        }

        "片方のパスにしか無い capture は、無い方のファイルで CaptureUnavailable" {
            val violations = ktFileContentRun(
                "feature/home/HomeScreen.kt" to ktFileContentEvaluationClassNamed("HomeScreen"),
                "core/CoreScreen.kt" to ktFileContentEvaluationClassNamed("CoreScreen"),
                paths = {
                    "feature" / capture("feature") / "*Screen".ktFile()
                    "core" / "*Screen".ktFile()
                },
            ) {
                ktFileContent {
                    `package`("**")
                    allow(`class`, captureValue("feature").replaceFirstChar { it.uppercase() } + "Screen")
                }
            }

            val cause = violations.singleUnchecked().cause
                .shouldBeInstanceOf<KatachiKtFileContentCaptureUnavailableException>()
            cause.name shouldBe "feature"
            cause.file shouldBe "core/CoreScreen.kt"
            cause.role shouldBe "Screen"
            cause.message.orEmpty().lines().first() shouldContain "core/CoreScreen.kt (role Screen, ktFileContent { } at "
            cause.message.orEmpty().filter { it.code > 127 } shouldBe ""
        }
    }
})
