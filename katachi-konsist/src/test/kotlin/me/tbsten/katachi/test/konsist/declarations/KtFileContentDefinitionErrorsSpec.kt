@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.util.Collections
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentDuplicateException
import me.tbsten.katachi.konsist.declarations.KatachiKtFileContentPatternException
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.konsist.fixtureProject

/** Definitions that cannot be evaluated: detected twice, empty blocks, and patterns that only fail with the placeholder value. */
class KtFileContentDefinitionErrorsSpec : FreeSpec({
    "二重の検出" - {
        "同じ役割の 2 つ目の ktFileContent は Duplicate" {
            var first: DeclarationSite? = null
            var second: DeclarationSite? = null
            val violations = ktFileContentRun(
                "src/HomeScreen.kt" to ktFileContentEvaluationClassNamed("HomeScreen"),
                paths = { "src" / "*".ktFile() },
            ) {
                first = DeclarationSite.capture(); ktFileContent {
                    `package`("**")
                    required(`class`, fileName)
                }
                second = DeclarationSite.capture(); ktFileContent {
                    `package`("**")
                    required(`class`, fileName)
                }
            }

            val unchecked = violations.singleUnchecked()
            unchecked.declaredAt shouldBe second
            val cause = unchecked.cause.shouldBeInstanceOf<KatachiKtFileContentDuplicateException>()
            cause.firstDeclaredAt shouldBe first
            cause.declaredAt shouldBe second
            cause.message.orEmpty().lines().first() shouldBe
                "Role Screen declares ktFileContent { } twice: at $first and at $second."
        }

        "ワイルドカードのモジュールキーの中のブロックは、モジュールごとに評価されても二重にならない" {
            // The module block runs once per module, so this one call makes one instance per module.
            val seen = Collections.synchronizedList(mutableListOf<String>())
            val violations = fixtureProject(
                "feature/home/build.gradle.kts" to "",
                "feature/home/src/main/kotlin/HomeScreen.kt" to ktFileContentEvaluationClassNamed("HomeScreen"),
                "feature/settings/build.gradle.kts" to "",
                "feature/settings/src/main/kotlin/SettingsScreen.kt" to ktFileContentEvaluationClassNamed("SettingsScreen"),
            ) { root ->
                architecture {
                    files = wholeTree()
                    "Screen".role {
                        layout {
                            "gradlew".file()
                            "feature/*" {
                                "build.gradle.kts".file()
                                mainSourceSet / kotlin / "*Screen".ktFile()
                                ktFileContent {
                                    `package`("**")
                                    seen += fileName
                                    required(`class`, fileName)
                                }
                            }
                        }
                    }
                }.validate(RealFileSystem(root), FileConstraintCheck())
            }

            violations.filterIsInstance<UncheckedFileConstraint>().shouldBeEmpty()
            seen.filterNot { it == "Sample" } shouldContainExactlyInAnyOrder listOf("HomeScreen", "SettingsScreen")
        }
    }

    "何も書いていないブロック" - {
        "どのファイルでも 1 行も書かなければ例外にならず、空のブロックと同じにすべてを違反にする" {
            val violations = ktFileContentRun(
                "src/HomeScreen.kt" to ktFileContentEvaluationClassNamed("HomeScreen"),
                paths = { "src" / "*".ktFile() },
            ) {
                ktFileContent { if (fileName == "NoSuchFile") required(`class`, fileName) }
            }

            violations.filterIsInstance<UncheckedFileConstraint>().shouldBeEmpty()
            violations.unsatisfiedLines() shouldBe listOf(
                "src/HomeScreen.kt: package com.example (line 1) | Not allowed: package com.example | Note: $NOTHING_WRITTEN",
                "src/HomeScreen.kt: HomeScreen (line 3) | Not allowed: class HomeScreen",
            )
        }

        "覆うファイルが 1 つも無ければ何も言わない" {
            // Written in "src" { } rather than on the role, which also covers the fixture's gradlew:
            // a covered file that is not .kt is KatachiKonsistNoKotlinFilesException, as for konsist { }.
            val violations = ktFileContentRun(paths = { "src" { "*".ktFile(); ktFileContent { } } }) { }

            violations.filterIsInstance<UncheckedFileConstraint>().shouldBeEmpty()
        }
    }

    "代わりの値でだけ読めないパターン" - {
        "代わりの値を読んだブロックのパターンの誤りは、定義を読んだ時点では落とさず、本当の値で評価する" {
            val violations = ktFileContentRun(
                "src/HomeViewModel.kt" to "package com.example\n\nclass HomeViewModel\nclass Home\n",
                paths = { "src" / "*ViewModel".ktFile() },
            ) {
                ktFileContent {
                    `package`("**")
                    required(`class`, fileName)
                    // Empty for the stand-in Sample only: "Home" for the real file.
                    allow(`class`, fileName.dropLast("ViewModel".length))
                }
            }

            violations.shouldBeEmpty()
        }

        "値を読まないブロックのパターンの誤りは、定義を読んだ時点で落とす" {
            shouldThrow<KatachiKtFileContentPatternException> {
                architecture {
                    "Screen".role {
                        layout { "src" / "*".ktFile() }
                        ktFileContent {
                            `package`("**")
                            `import`("a..b")
                        }
                    }
                }
            }
        }
    }
})
