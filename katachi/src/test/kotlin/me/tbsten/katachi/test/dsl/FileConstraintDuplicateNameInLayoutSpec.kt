package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.KatachiDuplicateFileConstraintNameException
import me.tbsten.katachi.dsl.architecture

/** Two constraints of one name inside `layout { }`. */
class FileConstraintDuplicateNameInLayoutSpec : FreeSpec({
    "layout { } の中の制約" - {
        "役割の制約と同じ名前なら、layout が評価されたときに落ちる" {
            // layout ブロックは遅延されるので、architecture { } の評価では中の名前がまだ分からない。
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("is public", check = silent())
                        layout {
                            "useCase" {
                                fileConstraint("is public", check = silent())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            val thrown = shouldThrow<KatachiDuplicateFileConstraintNameException> { arch.declaredFileConstraints() }
            thrown.role shouldBe "domain.UseCase"
            thrown.name shouldBe "is public"
            thrown.declaredAt.lineNumber shouldBe thrown.firstDeclaredAt.lineNumber + 3
        }

        "別のディレクトリのブロックでも、同じ役割なら落ちる" {
            val arch = architecture {
                "UseCase".role {
                    layout {
                        "core" {
                            fileConstraint("is public", check = silent())
                            "*.kt".file()
                        }
                        "feature" {
                            fileConstraint("is public", check = silent())
                            "*.kt".file()
                        }
                    }
                }
            }

            shouldThrow<KatachiDuplicateFileConstraintNameException> { arch.declaredFileConstraints() }
                .name shouldBe "is public"
        }

        "別の layout { } でも、同じ役割なら落ちる" {
            val arch = architecture {
                "UseCase".role {
                    layout { "core" { fileConstraint("is public", check = silent()) } }
                    layout { "feature" { fileConstraint("is public", check = silent()) } }
                }
            }

            shouldThrow<KatachiDuplicateFileConstraintNameException> { arch.declaredFileConstraints() }
                .name shouldBe "is public"
        }

        "ループで同じ宣言を 2 回通っても、1 つの制約なので落ちない" {
            val arch = architecture {
                "UseCase".role {
                    layout {
                        for (directory in listOf("core", "feature")) {
                            directory {
                                fileConstraint("is public", check = silent())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            arch.declaredFileConstraints().map { it.name } shouldContainExactly listOf("is public", "is public")
        }

        "同じ制約のオブジェクトを同じ名前で 2 か所に配っても、1 つの制約なので落ちない" {
            val shared = silent()
            val arch = architecture {
                "UseCase".role {
                    layout {
                        "core" {
                            fileConstraint("is public", check = shared)
                            "*.kt".file()
                        }
                        "feature" {
                            fileConstraint("is public", check = shared)
                            "*.kt".file()
                        }
                    }
                }
            }

            arch.declaredFileConstraints().map { it.name } shouldContainExactly listOf("is public", "is public")
        }
    }
})
