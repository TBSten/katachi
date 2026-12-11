@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.github.baole.konture.scope
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.io.File
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraintRange
import me.tbsten.katachi.dsl.KatachiFileConstraintDirectOnlyWithoutDirectoryException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konture.konture

/** `scope = DirectOnly`: a `konture { }` sees only the files of its own Role. */
class KontureDirectOnlyScopeSpec : FreeSpec({
    "scope = DirectOnly" - {
        // The fixture: an internal class directly in `util/`, and a public one a level below in
        // `util/ksp/`. "Every class is internal" holds for the first and not for the second, so
        // whether the second was covered is what the result says.
        fun utilFixture(use: (java.io.File) -> Unit) = fixtureProject(
            "util/Strings.kt" to UTIL_STRINGS_KT,
            "util/ksp/Symbols.kt" to UTIL_KSP_SYMBOLS_KT,
            use = use,
        )

        "名前付きの konture(scope = DirectOnly) は子ディレクトリのファイルを見ない" {
            utilFixture { root ->
                val projectArchitecture = architecture {
                    files = wholeTree()
                    "util".group {
                        "Util".role {
                            layout {
                                "gradlew".file()
                                "util" {
                                    "internal であること".konture(scope = FileConstraintRange.DirectOnly) {
                                        classes { should().beInternal() }
                                    }
                                    "*.kt".file()
                                    "ksp" { "*.kt".file() }
                                }
                            }
                        }
                    }
                }

                projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck()).shouldBeEmpty()
            }
        }

        "名前なしの konture(scope = DirectOnly) も子ディレクトリのファイルを見ない" {
            utilFixture { root ->
                val projectArchitecture = architecture {
                    files = wholeTree()
                    "util".group {
                        "Util".role {
                            layout {
                                "gradlew".file()
                                "util" {
                                    konture(scope = FileConstraintRange.DirectOnly) { classes { should().beInternal() } }
                                    "*.kt".file()
                                    "ksp" { "*.kt".file() }
                                }
                            }
                        }
                    }
                }

                projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck()).shouldBeEmpty()
            }
        }

        "scope を書かなければ子ディレクトリのファイルも見る" {
            utilFixture { root ->
                val projectArchitecture = architecture {
                    files = wholeTree()
                    "util".group {
                        "Util".role {
                            layout {
                                "gradlew".file()
                                "util" {
                                    "internal であること".konture { classes { should().beInternal() } }
                                    "*.kt".file()
                                    "ksp" { "*.kt".file() }
                                }
                            }
                        }
                    }
                }

                val failures = projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
                failures.map { it.path } shouldBe listOf("util/ksp/Symbols.kt")
            }
        }

        "役割直下の konture(scope = DirectOnly) は宣言時に落ちる" {
            shouldThrow<KatachiFileConstraintDirectOnlyWithoutDirectoryException> {
                architecture {
                    "util".group {
                        "Util".role {
                            konture(scope = FileConstraintRange.DirectOnly) { }
                            layout { "util" { "*.kt".file() } }
                        }
                    }
                }
            }
        }
    }
})
