@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.github.baole.konture.Konture
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.test.report.reportForTest
import me.tbsten.katachi.konture.KatachiKontureEmptySelectionException
import me.tbsten.katachi.konture.KatachiKontureRuleRefusedException
import me.tbsten.katachi.konture.KontureConstraintScope
import me.tbsten.katachi.konture.konture

/** Continues [KontureFailureSpec]. */
class KontureFailurePart3Spec : FreeSpec({
    "何も選ばない規則" - {
        "reason=Failed になり、KatachiKontureEmptySelectionException が役割・制約・suite を名指しして allowEmpty() を勧める" {
            // that() の綴り違い。Konture だけで書けば "No classes matched the filter criteria in that()" で落ちる。
            val violations = kontureRun("src/HomeViewModel.kt" to COMPOSABLE_VIEW_MODEL_KT) {
                classes {
                    that() nameEndsWith "ViewModl"
                    should() notDependOnPackages "androidx.compose.."
                }
            }

            val unchecked = violations.filterIsInstance<UncheckedFileConstraint>().single()
            unchecked.reason shouldBe UncheckedFileConstraintReason.Failed
            val cause = unchecked.cause.shouldBeInstanceOf<KatachiKontureEmptySelectionException>()
            cause.role shouldBe "domain.UseCase"
            cause.constraintName shouldBe "規約"
            cause.suite shouldBe "classes"
            cause.cause.shouldBeInstanceOf<AssertionError>()
            cause.message.orEmpty() shouldContain
                "The classes rule of Konture constraint \"規約\" of role \"domain.UseCase\" declared at ${cause.declaredAt} " +
                "selected nothing to check."
            cause.message.orEmpty() shouldContain "write allowEmpty() in the classes { } rule if it may select nothing"
            violations.reportForTest() shouldContain "Cause: me.tbsten.katachi.konture.KatachiKontureEmptySelectionException"
        }

        "綴りの合った that() なら、同じ規則が違反を報告する" {
            val violations = kontureRun("src/HomeViewModel.kt" to COMPOSABLE_VIEW_MODEL_KT) {
                classes {
                    that() nameEndsWith "ViewModel"
                    should() notDependOnPackages "androidx.compose.."
                }
            }

            violations.filterIsInstance<UnsatisfiedFileConstraint>().single().declaration shouldBe "HomeViewModel"
        }

        "4 種類の規則のどれでも断られ、suite の名前を持つ" {
            val rules: List<Pair<String, KontureConstraintScope.() -> Unit>> = listOf(
                "files" to { files { that().inPackage("com.nowhere.."); should() nameEndsWith ".kt" } },
                "classes" to { classes { that().inPackage("com.example.iu.."); should().beInternal() } },
                "functions" to { functions { that().haveName("nothing"); should().bePublic() } },
                "properties" to { properties { that().haveName("nothing"); should().beVal() } },
            )
            for ((suite, rule) in rules) {
                val violations = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT, block = rule)

                withClue(suite) {
                    violations.filterIsInstance<UncheckedFileConstraint>().single()
                        .cause.shouldBeInstanceOf<KatachiKontureEmptySelectionException>().suite shouldBe suite
                }
            }
        }

        "クラスを宣言しないファイルへの classes { } も、that() 無しで同じく断られる" {
            val violations = kontureRun("src/TopLevel.kt" to TOP_LEVEL_ONLY_KT) {
                classes { should().beInternal() }
            }

            violations.filterIsInstance<UncheckedFileConstraint>().single()
                .cause.shouldBeInstanceOf<KatachiKontureEmptySelectionException>().suite shouldBe "classes"
        }

        "何も選ばず should() も無い規則は、should() の無い規則として断られる" {
            val violations = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                classes { that() inPackage "com.nowhere.." }
            }

            violations.filterIsInstance<UncheckedFileConstraint>().single()
                .cause.shouldBeInstanceOf<KatachiKontureRuleRefusedException>().suite shouldBe "classes"
        }

        "利用者が書いた allowEmpty() は 4 種類の規則のどれでも効く" {
            val violations = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                files { allowEmpty(); that().inPackage("com.nowhere.."); should() nameEndsWith ".kt" }
                classes { allowEmpty(); that().inPackage("com.nowhere.."); should().beInternal() }
                functions { allowEmpty(); that().haveName("nothing"); should().bePublic() }
                properties { allowEmpty(); that().haveName("nothing"); should().beVal() }
            }

            violations shouldBe emptyList()
        }

        "覆うファイルがまだ 1 つも無い制約は、allowEmpty() が無くても評価されず緑" {
            val violations = kontureRun {
                classes {
                    that() inPackage "com.nowhere.."
                    should().beInternal()
                }
            }

            violations shouldBe emptyList()
        }
    }
})
