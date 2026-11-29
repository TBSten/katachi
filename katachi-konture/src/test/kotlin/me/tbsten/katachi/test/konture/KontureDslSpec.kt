
@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.KatachiFileConstraintNameException
import me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konture.konture

/**
 * Where `konture { }` can be written, and where it refuses to be.
 *
 * The vocabulary inside the block is Konture's and [KontureAssumptionsSpec]'s; this one is only
 * about the entry point — a top level function in a **different artifact** that takes
 * `FileConstraintScope` as a context parameter. That such a function resolves with no compiler
 * flag on the caller's side is already settled by `dsl/gradle/Modules.kt` and
 * `sample/custom-processor`, so what is left is the containment: the places it must not resolve.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.konture.test` にしてはいけない。
 * captureDeclarationSite() が自分のフレームを読み飛ばし、宣言位置が kotest 内部を指す。
 */
class KontureDslSpec : FreeSpec({
    "役割直下と layout の中の両方に書ける" {
        fixtureProject("core/domain/GetUser.kt" to GET_USER_KT) { root ->
            val projectArchitecture = architecture {
                files = wholeTree()
                "domain".group {
                    "UseCase".role {
                        "名前".konture { classes { should().beInternal() } }
                        layout {
                            // The fixture's project root marker. It is a real file in a tree the
                            // check walks whole, so the layout has to account for it.
                            "gradlew".file()
                            "core/domain" {
                                "*.kt".file()
                                konture { functions { that() haveName "invoke"; should().bePublic() } }
                            }
                        }
                    }
                }
            }

            // Two constraints declared in two different places of one role, both evaluated by
            // one `FileConstraintCheck()` on one walk, both satisfied. `konture { }` with an empty
            // block would be refused for declaring nothing, so each says something trivially
            // true about the one class the fixture holds.
            projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck()).shouldBeEmpty()
        }
    }

    "宣言された時点では 1 度も走らない" {
        var invocations = 0

        fixtureProject("core/domain/GetUser.kt" to GET_USER_KT) { root ->
            val projectArchitecture = architecture {
                files = wholeTree()
                "domain".group {
                    "UseCase".role {
                        "名前".konture { invocations++ }
                        layout {
                            "gradlew".file()
                            "core/domain" {
                                "*.kt".file()
                                konture { invocations++ }
                            }
                        }
                    }
                }
            }

            invocations shouldBe 0
            // A run that was not handed a check which evaluates constraints runs neither of
            // them -- and says so, which is what the `[UncheckedFileConstraint]` blocks below are.
            projectArchitecture.validate(RealFileSystem(root))
            invocations shouldBe 0
            // Handed one, it runs each block exactly once. That difference is the whole point
            // of the explicit wiring. (Both blocks are then refused for declaring no rule, which
            // is beside the point here.)
            projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
            invocations shouldBe 2
        }
    }

    "役割直下の konture は宣言時に FileConstraintScope へ届いている" - {
        // `konture { }` is a thin wrapper over `FileConstraintScope.fileConstraint`, and the two ways to
        // observe that from outside `:katachi` are the exceptions `fileConstraint` raises.
        "layout { } を 1 つも持たない役割に書くと落ちる" {
            shouldThrow<KatachiFileConstraintWithoutLayoutException> {
                architecture {
                    "domain".group {
                        "UseCase".role { "名前".konture { } }
                    }
                }
            }
        }

        "空白だけの名前は宣言時に落ちる" {
            shouldThrow<KatachiFileConstraintNameException> {
                architecture {
                    "domain".group {
                        "UseCase".role {
                            "   ".konture { }
                            layout { "core/domain" { "*.kt".file() } }
                        }
                    }
                }
            }
        }
    }

    "layout の中の konture は layout の評価時に FileConstraintScope へ届く" {
        // `layout { }` is deferred, so a constraint written inside one is declared when the
        // layout is flattened rather than when `architecture { }` is built. A broken name
        // therefore lands at the same moment a broken glob key would.
        fixtureProject("core/domain/GetUser.kt" to GET_USER_KT) { root ->
            val projectArchitecture = architecture {
                files = wholeTree()
                "domain".group {
                    "UseCase".role {
                        layout {
                            "gradlew".file()
                            "core/domain" {
                                "*.kt".file()
                                "\n".konture { }
                            }
                        }
                    }
                }
            }

            shouldThrow<KatachiFileConstraintNameException> {
                projectArchitecture.validate(RealFileSystem(root))
            }
        }
    }
})
