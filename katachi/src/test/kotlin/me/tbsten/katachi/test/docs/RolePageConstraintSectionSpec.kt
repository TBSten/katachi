package me.tbsten.katachi.test.docs

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.KatachiDuplicateFileConstraintNameException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.kotlin.ktFile

class RolePageConstraintSectionSpec : FreeSpec({
    "## Constraints の項目" - {
        fun pageWith(section: String?, name: String = "has a section"): String {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        example("GetUserUseCase")
                        fileConstraint(name, check = DescribedConstraint { section })
                        fileConstraint("plain", check = DescribedConstraint { null })
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }
            return arch.page("domain/UseCase.md")
        }

        "節を書いた制約は、その節の最初の見出しへのリンクになる" {
            val page = pageWith("## Kotlin file content\n\nBody.")
            page shouldContain "- [has a section](#kotlin-file-content)\n"
        }

        "名前に ] や [ や \\ を含んでいても、リンクの文字列だけがエスケープされて壊れない" {
            val page = pageWith("## Kotlin file content\n\nBody.", name = "a [b] c\\d (ktFileContent)")
            page shouldContain "- [a \\[b\\] c\\\\d (ktFileContent)](#kotlin-file-content)\n"
        }

        "節を書かなかった制約は名前だけのまま" {
            pageWith("## Custom") shouldContain "- plain"
        }

        "slug は小文字にし、空白は - にし、記号は落とす" {
            val page = pageWith("### Why: the (rule) & more_things!\n\nBody.")
            page shouldContain "- [has a section](#why-the-rule--more_things)\n"
        }

        "節が見出しで始まらないときは先頭の見出しを使う" {
            val page = pageWith("Intro line.\n\n## Real heading")
            page shouldContain "- [has a section](#real-heading)\n"
        }

        "同じ名前の別の制約が 2 つある役割は、ページを作る前に定義の時点で断られる" {
            // 項目は名前で並ぶ。名前が同じ別の制約は baseline でも見分けられないので、そもそも書けない。
            shouldThrow<KatachiDuplicateFileConstraintNameException> {
                architecture {
                    "domain".group {
                        "UseCase".role {
                            example("GetUserUseCase")
                            fileConstraint("naming", check = DescribedConstraint { "## A" })
                            fileConstraint("naming", check = DescribedConstraint { null })
                            layout { "useCase" / "*UseCase".ktFile() }
                        }
                    }
                }
            }.name shouldBe "naming"
        }

        "コードフェンスの中の見出しは飛ばし、開いた記号と同じ記号で閉じる" {
            val page = pageWith("```\n## Inside\n```\n\n~~~\n```\n## Still inside\n~~~\n\n## Real")
            page shouldContain "- [has a section](#real)\n"
        }

        "見出しがひとつも無い節のときは名前だけにする" {
            pageWith("just text") shouldContain "- has a section\n"
        }
    }
})
