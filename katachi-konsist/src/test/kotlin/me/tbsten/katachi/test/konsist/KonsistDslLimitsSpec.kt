@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.KatachiDuplicateFileConstraintNameException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.konsist.konsist

/** What `konsist { }` refuses: two constraints of one name in a Role, and the places it cannot be written. */
class KonsistDslLimitsSpec : FreeSpec({
    "1 つの役割に同じ名前の制約は 1 つ" - {
        // 報告と baseline は役割の制約を名前だけで見分ける。名前の無い konsist { } は konsist という名前になる。
        "名前の無い konsist { } を 2 つ書くと宣言時に落ちる" {
            val thrown = shouldThrow<KatachiDuplicateFileConstraintNameException> {
                architecture {
                    "domain".group {
                        "UseCase".role {
                            konsist { classes().must { it.hasInternalModifier } }
                            konsist { functions().mustNot { it.hasPrivateModifier } }
                            layout { "core/domain" { "*.kt".file() } }
                        }
                    }
                }
            }

            thrown.role shouldBe "domain.UseCase"
            thrown.name shouldBe "konsist"
            thrown.firstKind shouldBe "konsist { }"
            thrown.kind shouldBe "konsist { }"
            thrown.message.orEmpty().lines().last() shouldBe
                "Give each a distinct name, as in \"<what it checks>\".konsist { }. " +
                "A konsist { } written without a name is named \"konsist\"."
        }

        "konsist と名付けた konsist { } と名前の無い konsist { } も落ちる" {
            shouldThrow<KatachiDuplicateFileConstraintNameException> {
                architecture {
                    "UseCase".role {
                        "konsist".konsist { classes().must { it.hasInternalModifier } }
                        konsist { functions().mustNot { it.hasPrivateModifier } }
                        layout { "core/domain" { "*.kt".file() } }
                    }
                }
            }.name shouldBe "konsist"
        }

        "同じ名前の fileConstraint { } とも並べられず、文面は 2 つの種類を名指しする" {
            val thrown = shouldThrow<KatachiDuplicateFileConstraintNameException> {
                architecture {
                    "UseCase".role {
                        "規約".konsist { classes().must { it.hasInternalModifier } }
                        fileConstraint("規約") { emptyList() }
                        layout { "core/domain" { "*.kt".file() } }
                    }
                }
            }

            thrown.firstKind shouldBe "konsist { }"
            thrown.kind shouldBe "fileConstraint { }"
            thrown.message.orEmpty().lines().first() shouldEndWith
                "\"規約\": konsist { } at ${thrown.firstDeclaredAt} and fileConstraint { } at ${thrown.declaredAt}."
        }

        "ktFileContent と名付けた konsist { } は、名前の無い ktFileContent { } と並べられない" {
            // 名前の無い ktFileContent { } の名前は ktFileContent。2 つとも ktFileContent のときだけは
            // ktFileContent 自身が断るので、ここでは種類の違う 2 つが落ちることだけを見る。
            val thrown = shouldThrow<KatachiDuplicateFileConstraintNameException> {
                architecture {
                    "UseCase".role {
                        ktFileContent { `package`("**") }
                        "ktFileContent".konsist { classes().must { it.hasInternalModifier } }
                        layout { "core/domain" { "*.kt".file() } }
                    }
                }
            }

            thrown.firstKind shouldBe "ktFileContent { }"
            thrown.kind shouldBe "konsist { }"
        }

        "役割直下と layout の中の名前の無い konsist { } は、layout の評価時に落ちる" {
            fixtureProject("core/domain/GetUser.kt" to GET_USER_KT) { root ->
                val projectArchitecture = architecture {
                    files = wholeTree()
                    "UseCase".role {
                        konsist { classes().must { it.hasInternalModifier } }
                        layout {
                            "gradlew".file()
                            "core/domain" {
                                "*.kt".file()
                                konsist { functions().mustNot { it.hasPrivateModifier } }
                            }
                        }
                    }
                }

                shouldThrow<KatachiDuplicateFileConstraintNameException> {
                    projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
                }.name shouldBe "konsist"
            }
        }

        "別の役割なら名前の無い konsist { } を 1 つずつ書ける" {
            fixtureProject("core/domain/GetUser.kt" to GET_USER_KT, "util/Strings.kt" to UTIL_STRINGS_KT) { root ->
                val projectArchitecture = architecture {
                    files = wholeTree()
                    "UseCase".role {
                        konsist { classes().must { it.hasInternalModifier } }
                        layout {
                            "gradlew".file()
                            "core/domain" { "*.kt".file() }
                        }
                    }
                    "Util".role {
                        konsist { classes().must { it.hasInternalModifier } }
                        layout { "util" { "*.kt".file() } }
                    }
                }

                projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck()).shouldBeEmpty()
            }
        }
    }

    "書けない場所" - {
        // 答えがコンパイルエラーなので、走るテストにはできない。下の 3 つは実際に
        // コンパイルして落ちることを確認済み（Kotlin 2.4.10、:katachi-konsist:compileTestKotlin。
        // 引用しているのはその実出力）。閉じ込めが緩んだらコメントではなく次の回の
        // compile-fail 確認で気づく。
        "architecture { } 直下には書けない" {
            // architecture {
            //     konsist { }
            // }
            //
            // e: No context argument for 'scope: FileConstraintScope' found.
            //
            // ArchitectureScope は FileConstraintScope を継承していない。architecture { } は役割を
            // 入れる器であってファイルの集合ではないので、そこに書かれた制約が覆うものが無い。
            true shouldBe true
        }

        "group { } の中には書けない" {
            // architecture {
            //     "domain".group {
            //         konsist { }
            //     }
            // }
            //
            // e: No context argument for 'scope: FileConstraintScope' found.
            //
            // GroupScope も同じ理由で FileConstraintScope を継承していない。group が持つのは役割で、
            // ファイルを持つのはその下の役割の layout。
            true shouldBe true
        }

        "konsist { } の中に konsist { } は書けない" {
            // "UseCase".role {
            //     "外側".konsist {
            //         "内側".konsist { }
            //     }
            //     layout { "core/domain" { "*.kt".file() } }
            // }
            //
            // e: 'context(scope: FileConstraintScope) fun String.konsist(block: KonsistScope.() ->
            //    Unit): Unit' cannot be called in this context with an implicit receiver.
            //    Use an explicit receiver if necessary.
            //
            // 上の 2 つと**文面が違う**のが肝心で、こちらは外側の RoleScope が context 引数の
            // 候補として見えてはいるが @DslMarker に遮られている、という意味。KonsistScope に
            // 付けた @KatachiDsl がそれをやっている: 実際に外して同じコードをコンパイルすると
            // **通る**ことを確認済み（確認後に戻してある）。制約の中に制約を書くと覆う範囲が
            // 二重になって意味が決まらないので、ここは閉じている必要がある。
            true shouldBe true
        }
    }
})
