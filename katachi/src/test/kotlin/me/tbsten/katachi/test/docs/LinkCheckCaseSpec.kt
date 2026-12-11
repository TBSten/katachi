package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.docs.KatachiDocumentPathCaseCollisionException
import me.tbsten.katachi.dsl.architecture

/** Pages whose names differ only in case. */
class LinkCheckCaseSpec : FreeSpec({
    "大文字小文字だけが違うページ" - {
        "識別子の大文字小文字だけが違う役割が検出される" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role { }
                    "usecase".role { }
                }
            }

            val exception = shouldThrow<KatachiDocumentPathCaseCollisionException> { arch.documents() }

            exception.collisions shouldContainExactly
                listOf(listOf("domain/UseCase.md", "domain/usecase.md"))
        }

        "ルート直下の Readme はルートの README.md と衝突する" {
            val arch = architecture { "Readme".role { } }

            val exception = shouldThrow<KatachiDocumentPathCaseCollisionException> { arch.documents() }

            exception.collisions shouldContainExactly listOf(listOf("README.md", "Readme.md"))
        }

        "例外は両方のページと、それを出した宣言を名指しする" {
            val arch = architecture { "Readme".role { } }

            val exception = shouldThrow<KatachiDocumentPathCaseCollisionException> { arch.documents() }

            exception.message.orEmpty() shouldContain "\"README.md\" -- The documentation root"
            exception.message.orEmpty() shouldContain "\"Readme.md\" -- Role \"Readme\" at LinkCheckCaseSpec.kt:"
        }

        "複数の衝突が1つの例外にまとまる" {
            val arch = architecture {
                "Readme".role { }
                "domain".group {
                    "UseCase".role { }
                    "usecase".role { }
                }
            }

            val exception = shouldThrow<KatachiDocumentPathCaseCollisionException> { arch.documents() }

            exception.collisions.size shouldBe 2
            exception.message.orEmpty() shouldContain
                "4 documentation pages differ only in case"
        }
    }
})
