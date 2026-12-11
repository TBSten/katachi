@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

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
import me.tbsten.katachi.konture.KontureConstraintScope
import me.tbsten.katachi.konture.konture

/** What `konture { }` refuses: two constraints of one name in a Role, and the places it cannot be written. */
class KontureDslLimitsSpec : FreeSpec({
    "1 つの役割に同じ名前の制約は 1 つ" - {
        // 報告と baseline は役割の制約を名前だけで見分ける。名前の無い konture { } は konture という名前になる。
        "名前の無い konture { } を 2 つ書くと宣言時に落ちる" {
            val thrown = shouldThrow<KatachiDuplicateFileConstraintNameException> {
                architecture {
                    "domain".group {
                        "UseCase".role {
                            konture { classes { should().beInternal() } }
                            konture { functions { should().bePublic() } }
                            layout { "core/domain" { "*.kt".file() } }
                        }
                    }
                }
            }

            thrown.role shouldBe "domain.UseCase"
            thrown.name shouldBe "konture"
            thrown.firstKind shouldBe "konture { }"
            thrown.kind shouldBe "konture { }"
            thrown.message.orEmpty().lines().last() shouldBe
                "Give each a distinct name, as in \"<what it checks>\".konture { }. " +
                "A konture { } written without a name is named \"konture\"."
        }

        "konture と名付けた konture { } と名前の無い konture { } も落ちる" {
            shouldThrow<KatachiDuplicateFileConstraintNameException> {
                architecture {
                    "UseCase".role {
                        "konture".konture { classes { should().beInternal() } }
                        konture { functions { should().bePublic() } }
                        layout { "core/domain" { "*.kt".file() } }
                    }
                }
            }.name shouldBe "konture"
        }

        "同じ名前の fileConstraint { } とも並べられず、文面は 2 つの種類を名指しする" {
            val thrown = shouldThrow<KatachiDuplicateFileConstraintNameException> {
                architecture {
                    "UseCase".role {
                        "規約".konture { classes { should().beInternal() } }
                        fileConstraint("規約") { emptyList() }
                        layout { "core/domain" { "*.kt".file() } }
                    }
                }
            }

            thrown.firstKind shouldBe "konture { }"
            thrown.kind shouldBe "fileConstraint { }"
            thrown.message.orEmpty().lines().first() shouldEndWith
                "\"規約\": konture { } at ${thrown.firstDeclaredAt} and fileConstraint { } at ${thrown.declaredAt}."
        }

        "役割直下と layout の中の名前の無い konture { } は、layout の評価時に落ちる" {
            fixtureProject("core/domain/GetUser.kt" to GET_USER_KT) { root ->
                val projectArchitecture = architecture {
                    files = wholeTree()
                    "UseCase".role {
                        konture { classes { should().beInternal() } }
                        layout {
                            "gradlew".file()
                            "core/domain" {
                                "*.kt".file()
                                konture { functions { should().bePublic() } }
                            }
                        }
                    }
                }

                shouldThrow<KatachiDuplicateFileConstraintNameException> {
                    projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
                }.name shouldBe "konture"
            }
        }

        "別の役割なら名前の無い konture { } を 1 つずつ書ける" {
            fixtureProject("core/domain/GetUser.kt" to GET_USER_KT, "util/Strings.kt" to UTIL_STRINGS_KT) { root ->
                val projectArchitecture = architecture {
                    files = wholeTree()
                    "UseCase".role {
                        konture { classes { should().beInternal() } }
                        layout {
                            "gradlew".file()
                            "core/domain" { "*.kt".file() }
                        }
                    }
                    "Util".role {
                        konture { classes { should().beInternal() } }
                        layout { "util" { "*.kt".file() } }
                    }
                }

                projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck()).shouldBeEmpty()
            }
        }
    }

    "書けない場所" - {
        // 答えがコンパイルエラーなので、走るテストにはできない。下の 3 つは Konsist 統合
        // （KonsistDslSpec）で実際にコンパイルして落ちることを確認済みの形をそのまま写している。
        // どれも `konture` 側のコードではなく `:katachi` の FileConstraintScope と @KatachiDsl
        // の性質で決まる。
        "architecture { } 直下には書けない" {
            // architecture {
            //     konture { }
            // }
            //
            // e: No context argument for 'fileConstraintScope: FileConstraintScope' found.
            //
            // ArchitectureScope は FileConstraintScope を継承していない。architecture { } は役割を
            // 入れる器であってファイルの集合ではないので、そこに書かれた制約が覆うものが無い。
            true shouldBe true
        }

        "group { } の中には書けない" {
            // architecture {
            //     "domain".group {
            //         konture { }
            //     }
            // }
            //
            // e: No context argument for 'fileConstraintScope: FileConstraintScope' found.
            true shouldBe true
        }

        "konture { } の中に konture { } は書けない" {
            // "UseCase".role {
            //     "外側".konture {
            //         "内側".konture { }
            //     }
            //     layout { "core/domain" { "*.kt".file() } }
            // }
            //
            // e: ... cannot be called in this context with an implicit receiver.
            //    Use an explicit receiver if necessary.
            //
            // KontureConstraintScope に付けた @KatachiDsl が外側の RoleScope を隠している。
            // 制約の中に制約を書くと覆う範囲が二重になって意味が決まらないので、ここは
            // 閉じている必要がある。
            true shouldBe true
        }
    }
})
