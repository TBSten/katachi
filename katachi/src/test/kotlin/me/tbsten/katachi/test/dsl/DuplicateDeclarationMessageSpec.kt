package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.DeclarationKind
import me.tbsten.katachi.dsl.KatachiDuplicateDeclarationException
import me.tbsten.katachi.dsl.architecture

/** The message of a duplicate declaration. */
class DuplicateDeclarationMessageSpec : FreeSpec({
    "エラーメッセージに最初の宣言位置と2回目の宣言位置の両方が出る" {
        val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
            architecture {
                "domain".group {
                    "UseCase".role { }
                    "UseCase".role { }
                }
            }
        }

        thrown.firstDeclaredAt.fileName shouldBe "DuplicateDeclarationMessageSpec.kt"
        thrown.declaredAt.fileName shouldBe "DuplicateDeclarationMessageSpec.kt"
        thrown.firstDeclaredAt.lineNumber shouldBe thrown.declaredAt.lineNumber - 1
        thrown.message!!.shouldContain(thrown.firstDeclaredAt.toString())
        thrown.message!!.shouldContain(thrown.declaredAt.toString())
    }

    // group と役割で文面の形を揃えたことの証拠。ここが崩れたら「同じ例外なのに2通りの
    // 言い回しがある」状態に戻っている。
    "group の重複は kind と scope から組み立てた文面になる" {
        val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
            architecture {
                "domain".group { }
                "domain".group { }
            }
        }

        thrown.kind shouldBe DeclarationKind.Group
        thrown.scope shouldBe "the root of architecture { }"
        thrown.message shouldBe listOf(
            "Duplicate group \"domain\" declared at ${thrown.declaredAt}.",
            "It was already declared at ${thrown.firstDeclaredAt}, in the root of architecture { }.",
            "Group names must be unique among the groups declared under the same parent.",
        ).joinToString("\n")
    }

    "役割の重複も同じ形の文面になる" {
        val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
            architecture {
                "domain".group {
                    "UseCase".role { }
                    "UseCase".role { }
                }
            }
        }

        thrown.kind shouldBe DeclarationKind.Role
        thrown.scope shouldBe "group \"domain\""
        thrown.message shouldBe listOf(
            "Duplicate role \"UseCase\" declared at ${thrown.declaredAt}.",
            "It was already declared at ${thrown.firstDeclaredAt}, in group \"domain\".",
            "Role names must be unique within a group. The same name may be reused in a different group.",
        ).joinToString("\n")
    }
})
