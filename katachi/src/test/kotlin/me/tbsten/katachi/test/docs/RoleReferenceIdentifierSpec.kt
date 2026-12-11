package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.docs.KatachiDocumentPathCollisionException
import me.tbsten.katachi.dsl.architecture

/** Reads better than a negated `shouldContain` in a loop, and says what the loop is looking for. */
private infix fun String.shouldNotContainSection(heading: String) {
    withClue("$heading が出ている:\n$this") {
        contains(heading) shouldBe false
    }
}

/** Clashing identifiers in the Role reference, and what building it does not do. */
class RoleReferenceIdentifierSpec : FreeSpec({
    "識別子の衝突" - {
        "group の README と同じ名前の役割は例外になる" {
            val arch = architecture {
                "domain".group {
                    "README".role { }
                }
            }

            val exception = shouldThrow<KatachiDocumentPathCollisionException> { arch.documents() }

            exception.path shouldBe "domain/README.md"
            exception.message.orEmpty() shouldContain "Group \"domain\" already produced it"
        }

        "ルート README と同じ名前の役割も例外になる" {
            val arch = architecture { "README".role { } }

            val exception = shouldThrow<KatachiDocumentPathCollisionException> { arch.documents() }

            exception.path shouldBe "README.md"
            withClue("ルートは定義のどの行からも生まれないので、指す先が無い") {
                exception.message.orEmpty() shouldContain "The documentation root already produced it, and"
            }
        }

        "衝突の例外は宣言位置を両方とも名指しする" {
            val arch = architecture {
                "domain".group {
                    "README".role { }
                }
            }

            val exception = shouldThrow<KatachiDocumentPathCollisionException> { arch.documents() }

            exception.firstDeclaredAt.fileName shouldBe "RoleReferenceIdentifierSpec.kt"
            exception.declaredAt.fileName shouldBe "RoleReferenceIdentifierSpec.kt"
        }
    }

    "ページの組み立てはファイルシステムを1度も読まない" {
        val arch = architecture {
            "domain".group {
                "UseCase".role { layout { "useCase" { "*UseCase.kt".file() } } }
            }
        }

        withClue("読んだら ForbiddenFileSystem が投げるので、例外が出ないことが証拠になる") {
            arch.documents().keys.size shouldBe 3
        }
    }

    "ファイル構成の節は declarations { } がまだ無いので出ない" {
        val arch = architecture {
            "domain".group {
                "UseCase".role { layout { "useCase" { "*UseCase.kt".file() } } }
            }
        }

        arch.documents().values.forEach { page ->
            page shouldNotContainSection "## ファイル構成"
        }
    }
})
