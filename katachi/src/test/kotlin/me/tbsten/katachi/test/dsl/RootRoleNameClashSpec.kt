package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.DeclarationKind
import me.tbsten.katachi.dsl.KatachiDuplicateDeclarationException
import me.tbsten.katachi.dsl.architecture

/** Name clashes of root Roles. */
class RootRoleNameClashSpec : FreeSpec({
    "名前の衝突" - {
        "ルート直下で同名の役割を2回宣言するとエラーになる" {
            val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
                architecture {
                    "Readme".role { }
                    "Readme".role { }
                }
            }

            thrown.name shouldBe "Readme"
            thrown.kind shouldBe DeclarationKind.Role
            thrown.firstKind shouldBe DeclarationKind.Role
            thrown.scope shouldBe "the root of architecture { }"
        }

        "ルート直下で group と同名の役割を宣言するとエラーになる" {
            val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
                architecture {
                    "domain".group { }
                    "domain".role { }
                }
            }

            thrown.name shouldBe "domain"
            thrown.kind shouldBe DeclarationKind.Role
            thrown.firstKind shouldBe DeclarationKind.Group
        }

        "ルート直下で役割と同名の group を宣言してもエラーになる" {
            val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
                architecture {
                    "domain".role { }
                    "domain".group { }
                }
            }

            thrown.name shouldBe "domain"
            thrown.kind shouldBe DeclarationKind.Group
            thrown.firstKind shouldBe DeclarationKind.Role
        }

        "group と役割の衝突は、同種の重複とは違う理由と直し方を出す" {
            val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
                architecture {
                    "domain".group { }
                    "domain".role { }
                }
            }

            thrown.message shouldBe listOf(
                "Duplicate role \"domain\" declared at ${thrown.declaredAt}.",
                "A group of that name was already declared at ${thrown.firstDeclaredAt}, " +
                    "in the root of architecture { }.",
                "A group and a role in the root of architecture { } would both be referred to " +
                    "as \"domain\". Rename one of them.",
            ).joinToString("\n")
        }

        "外側のスコープを掴んで、評価中のルート直下の役割と同名の group を差し込んでもエラーになる" {
            val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
                architecture {
                    val root = this
                    "domain".role {
                        with(root) { "domain".group { } }
                    }
                }
            }

            thrown.name shouldBe "domain"
        }

        // ルートと group の中で規則が同じであることの証拠。かつては group の中だけ
        // group 名と役割名が別々の名前空間で、この定義は通っていた。
        "group の中でも同名の group と役割を宣言するとエラーになる" {
            val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
                architecture {
                    "x".group {
                        "domain".group { }
                        "domain".role { }
                    }
                }
            }

            thrown.name shouldBe "domain"
            thrown.kind shouldBe DeclarationKind.Role
            thrown.firstKind shouldBe DeclarationKind.Group
            thrown.scope shouldBe "group \"x\""
        }

        "ルート直下の役割と、group の中の同名の役割は衝突しない" {
            val arch = architecture {
                "UseCase".role { }
                "domain".group { "UseCase".role { } }
            }

            arch.allRoles.map { it.qualifiedName } shouldContainExactly
                listOf("UseCase", "domain.UseCase")
        }
    }
})
