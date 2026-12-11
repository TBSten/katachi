package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.FileConstraintAllowedList
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintFix
import me.tbsten.katachi.dsl.FileConstraintReason

/** Where the one line of the rule that said no is declared. */
private val RULE_SITE: DeclarationSite = DeclarationSite("UseCaseRole.kt", 16)

/** Answers with [failure] about every file it is handed. */
private fun answering(failure: (String) -> FileConstraintFailure): FileConstraint =
    FileConstraint { subject -> subject.files.map(failure) }

/** The report of [arch] over a tree holding `core/domain/GetUserUseCase.kt` only. */
private fun reportOf(arch: Architecture): String =
    arch.validate(repositoryOf { "core/domain" { "GetUserUseCase.kt"() } }, FileConstraintCheck()).report()

/** The text of the details block: one line per item, the layout after the rule's line, ASCII only. */
class FileConstraintDetailsTextSpec : FreeSpec({
    "理由・見出し・項目・直し方の文は改行の前までを1行で出す" {
        val arch = useCaseArchitecture(
            answering { file ->
                FileConstraintFailure(
                    file = file,
                    reasons = listOf(FileConstraintReason("Not\nallowed", "class Foo\nsecond line")),
                    allowed = FileConstraintAllowedList("Allowed\nhere", listOf("  interface Foo  \nrest")),
                    howToFix = listOf(FileConstraintFix("Rename it\nplease")),
                )
            },
        )

        reportOf(arch).lines().drop(4) shouldBe listOf(
            "  Not: class Foo",
            "  Allowed:",
            "    interface Foo",
            "  Declared at: UseCaseRole.kt:12",
            "",
            "  How to fix:",
            "    - Rename it",
        )
    }

    "layout の中の制約は、規則の行の後ろに layout を添える" {
        val arch = architectureOf {
            "domain".group {
                "UseCase".role {
                    layout {
                        "core/domain" {
                            fileConstraint(
                                name = "ktFileContent",
                                declaredAt = FILE_CONSTRAINT_DETAILS_REPORT_CONSTRAINT_SITE,
                                check = answering { file -> FileConstraintFailure(file, ruleDeclaredAt = RULE_SITE) },
                            )
                            "*.kt".file()
                        }
                    }
                }
            }
        }

        reportOf(arch).lines().last() shouldBe "  Declared at: UseCaseRole.kt:16 (layout of core/domain)"
    }

    "katachi が書く文面に非 ASCII が混ざらない" {
        val arch = useCaseArchitecture(
            answering { file ->
                FileConstraintFailure(
                    file = file,
                    declaration = "Foo",
                    line = 1,
                    reasons = listOf(FileConstraintReason("Not allowed", "class Foo")),
                    allowed = FileConstraintAllowedList("Allowed here", emptyList()),
                    howToFix = listOf(FileConstraintFix("Remove it", code = listOf("not.allow(`class`, \"Foo\")"))),
                    ruleDeclaredAt = RULE_SITE,
                )
            },
        )

        reportOf(arch).filterNot { it.code < 128 } shouldBe ""
    }
})
