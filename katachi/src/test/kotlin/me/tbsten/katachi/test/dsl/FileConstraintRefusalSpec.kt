package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.KatachiFileConstraintNameException
import me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.flattenLayout

/**
 * What refuses to be written: a constraint with a name it cannot have, and one on a Role without a layout.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.dsl` にしてはいけない（FileConstraintDeclarationSpec と同じ理由）。
 */
class FileConstraintRefusalSpec : FreeSpec({
    "制約名の検証" - {
        "空白だけの名前は宣言時に落ちる" {
            val thrown = shouldThrow<KatachiFileConstraintNameException> {
                architecture {
                    "domain".group {
                        "UseCase".role {
                            fileConstraint("   ", check = silent())
                            layout { "useCase" / "*.kt".file() }
                        }
                    }
                }
            }

            thrown.name shouldBe "   "
            thrown.declaredAt.fileName shouldBe "FileConstraintRefusalSpec.kt"
        }

        "改行を含む名前は宣言時に落ちる" {
            val thrown = shouldThrow<KatachiFileConstraintNameException> {
                architecture {
                    "domain".group {
                        "UseCase".role {
                            fileConstraint("invoke を\n持つこと", check = silent())
                            layout { "useCase" / "*.kt".file() }
                        }
                    }
                }
            }

            thrown.name shouldBe "invoke を\n持つこと"
            // 文面自体が1行に畳まれていないと、レポートの形が壊れる。
            thrown.message.orEmpty().lines().first() shouldBe
                "Invalid constraint name \"invoke を\\n持つこと\" declared at ${thrown.declaredAt}."
        }

        "layout { } の中の名前は、layout が評価されたときに落ちる" {
            // layout ブロックは遅延されるので、中の値の誤りは平坦化が最初に見られる瞬間になる。
            // 壊れた glob キーと同じ扱い。
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        layout { "useCase" { fileConstraint("   ", check = silent()) } }
                    }
                }
            }

            shouldThrow<KatachiFileConstraintNameException> { arch.flattenLayout() }
                .name shouldBe "   "
        }
    }

    "layout を持たない役割" - {
        "制約を書くと宣言時に落ちる" {
            val thrown = shouldThrow<KatachiFileConstraintWithoutLayoutException> {
                architecture {
                    "domain".group {
                        "UseCase".role { fileConstraint("invoke を持つこと", check = silent()) }
                    }
                }
            }

            thrown.role shouldBe "UseCase"
            thrown.declaredAt.fileName shouldBe "FileConstraintRefusalSpec.kt"
        }

        "制約を書かなければ落ちない" {
            architecture {
                "domain".group { "UseCase".role { } }
            }.allRoles.single().layouts.shouldBeEmpty()
        }
    }
})
