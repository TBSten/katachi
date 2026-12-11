@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konsist.KatachiKonsistNoExpectationException
import me.tbsten.katachi.konsist.konsist

/** One failing `konsist { }` does not take the others down: a second block is still evaluated, and so is a Role-level one. */
class KonsistBlockIsolationSpec : FreeSpec({
    "1つ目の konsist ブロックが落ちても、2つ目は評価される" {
        fixtureProject(
            "gradlew" to "#!/bin/sh\n",
            "src/PublicThing.kt" to PUBLIC_THING_KT,
        ) { root ->
            @OptIn(ExperimentalKatachiApi::class)
            val projectArchitecture = architecture {
                files = wholeTree()
                "domain".group {
                    "UseCase".role {
                        layout {
                            "gradlew".file()
                            "src" {
                                "*.kt".file()
                                "何も期待しない".konsist { classes() }
                                "internal であること".konsist { classes().must { it.hasInternalModifier } }
                            }
                        }
                    }
                }
            }

            val violations = projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())

            violations.filterIsInstance<UncheckedFileConstraint>().single().constraintName shouldBe "何も期待しない"
            val unsatisfied = violations.filterIsInstance<UnsatisfiedFileConstraint>().single()
            unsatisfied.constraintName shouldBe "internal であること"
            unsatisfied.path shouldBe "src/PublicThing.kt"
        }
    }

    "役割直下の konsist 制約" - {
        "落ちても1行目がドットにならない" {
            fixtureProject(
                "gradlew" to "#!/bin/sh\n",
                "src/PublicThing.kt" to PUBLIC_THING_KT,
            ) { root ->
                @OptIn(ExperimentalKatachiApi::class)
                val projectArchitecture = architecture {
                    files = wholeTree()
                    "domain".group {
                        "UseCase".role {
                            // must を呼ばないので必ず落ちる。役割直下 (anchor = null) に書いて
                            // いるのが本題: path はここでは実在する "src" ディレクトリに解決
                            // されるはずで、"." にはならない (anchorsOf, LayoutFileConstraints.kt)。
                            "規約".konsist { classes() }
                            layout {
                                "gradlew".file()
                                "src" { "*.kt".file() }
                            }
                        }
                    }
                }

                val unchecked = projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
                    .filterIsInstance<UncheckedFileConstraint>()
                    .single()

                unchecked.path shouldNotBe "."
                unchecked.path shouldBe "src"
                unchecked.cause.shouldBeInstanceOf<KatachiKonsistNoExpectationException>()
            }
        }
    }
})
