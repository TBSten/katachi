package me.tbsten.katachi.test.check

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.IOException
import me.tbsten.katachi.check.KatachiArchitectureAssertionError
import me.tbsten.katachi.check.UncheckedFile
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.KatachiUnresolvableModulePatternException
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.test.dsl.files.failingAt
import me.tbsten.katachi.test.dsl.files.failingToListAt

/**
 * The traversal carrying on past a path it could not check.
 *
 * Everything lives under `src/`, which module discovery never walks into, so the only thing
 * a failing path affects is the walk itself — which is what these specs are about.
 */
class ScanFailureSpec : FreeSpec({
    "ファイル単位" - {
        "何も投げなければ Broken.kt も普通の違反として報告される" {
            scanFailureDefinition.validate(scanFailureTree).labels() shouldBe listOf(
                "[UnexpectedFile] src/Broken.kt",
                "[UnexpectedFile] src/notes.md",
                "[UnexpectedFile] src/other.md",
                "[MissingFile] src/Missing.kt",
            )
        }

        "1ファイルで例外が出ても残りの違反はすべて報告される" {
            scanFailureDefinition
                .validate(scanFailureTree.failingAt(brokenFile) { IOException("cannot read it") })
                .labels() shouldBe listOf(
                "[UnexpectedFile] src/notes.md",
                "[UnexpectedFile] src/other.md",
                "[MissingFile] src/Missing.kt",
                "[UncheckedFile] src/Broken.kt",
            )
        }

        "例外が出たファイルは UncheckedFile として握った例外つきで報告される" {
            val violations = scanFailureDefinition
                .validate(scanFailureTree.failingAt(brokenFile) { IOException("cannot read it") })

            val unchecked = violations.filterIsInstance<UncheckedFile>().single()
            unchecked.path shouldBe "src/Broken.kt"
            unchecked.cause.shouldBeInstanceOf<IOException>()
            violations.report() shouldContain "[UncheckedFile] src/Broken.kt"
        }
    }

    "ディレクトリ単位" - {
        val siblingDefinition = layoutArchitecture {
            "src" {
                "broken" { anyFile() }
                "other" { "App".ktFile() }
            }
        }
        val siblingTree = repositoryOf {
            "src" {
                "broken" { "a.kt"() }
                "other" { "App.kt"(); "notes.md"() }
            }
        }

        "list が失敗しても兄弟ディレクトリの走査は続く" {
            siblingDefinition
                .validate(siblingTree.failingToListAt("/repo/src/broken") { IOException("cannot list it") })
                .labels() shouldBe listOf(
                "[UnexpectedFile] src/other/notes.md",
                "[UncheckedDirectory] src/broken",
            )
        }
    }

    "握ってはいけない例外" - {
        "StackOverflowError はそのまま投げられる" {
            shouldThrow<StackOverflowError> {
                scanFailureDefinition.validate(scanFailureTree.failingAt(brokenFile) { StackOverflowError() })
            }
        }

        "KatachiArchitectureAssertionError はそのまま投げられる" {
            shouldThrow<KatachiArchitectureAssertionError> {
                scanFailureDefinition.validate(
                    scanFailureTree.failingAt(brokenFile) {
                        KatachiArchitectureAssertionError(violations = emptyList(), maxViolations = 1)
                    },
                )
            }
        }

        "LinkageError はそのまま投げられる" {
            shouldThrow<NoClassDefFoundError> {
                scanFailureDefinition.validate(scanFailureTree.failingAt(brokenFile) { NoClassDefFoundError("SomeClass") })
            }
        }
    }

    "握ってよい例外" - {
        "KatachiInternalException は UncheckedFile になる" {
            scanFailureDefinition
                .validate(scanFailureTree.failingAt(brokenFile) { KatachiUnresolvableModulePatternException(":app") })
                .labels() shouldContain "[UncheckedFile] src/Broken.kt"
        }
    }
})
