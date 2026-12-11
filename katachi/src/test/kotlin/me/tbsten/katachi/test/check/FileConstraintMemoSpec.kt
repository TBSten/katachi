package me.tbsten.katachi.test.check

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.KatachiFileConstraintMemoTypeException
import me.tbsten.katachi.dsl.KatachiProjectRootNotFoundException
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.processor.process
import me.tbsten.katachi.test.dsl.files.fakeFileSystem

/** `memo`, and `process` answering without throwing. */
class FileConstraintMemoSpec : FreeSpec({
    "memo" - {
        "同じ run の2つの制約が同じキーで同じインスタンスを受け取る" {
            val handed = mutableListOf<ScratchValue>()
            var created = 0
            val memoizing = FileConstraint { subject ->
                handed += subject.memo("scope", ScratchValue::class) {
                    created++
                    ScratchValue("once")
                }
                emptyList()
            }
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("first", check = memoizing)
                        layout { "alpha" { fileConstraint("second", check = memoizing); "*.kt".file() } }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck()).shouldBeEmpty()

            created shouldBe 1
            handed.size shouldBe 2
            handed[0] shouldBeSameInstanceAs handed[1]
        }

        "別の型で同じキーを使うと KatachiFileConstraintMemoTypeException になる" {
            val asValue = FileConstraint { subject ->
                subject.memo("scope", ScratchValue::class) { ScratchValue("once") }
                emptyList()
            }
            val asText = FileConstraint { subject ->
                subject.memo("scope", StringBuilder::class) { StringBuilder("other") }
                emptyList()
            }
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        fileConstraint("value", check = asValue)
                        layout { "alpha" { fileConstraint("text", check = asText); "*.kt".file() } }
                    }
                }
            }

            val unchecked = arch
                .validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())
                .unchecked()
                .single()

            unchecked.constraintName shouldBe "text"
            unchecked.reason shouldBe UncheckedFileConstraintReason.Failed
            val cause = unchecked.cause.shouldBeInstanceOf<KatachiFileConstraintMemoTypeException>()
            cause.key shouldBe "scope"
            cause.expected shouldBe StringBuilder::class
            cause.actual shouldBe ScratchValue::class
        }
    }

    "process は投げずに答える" - {
        val withFileConstraint = { check: FileConstraint ->
            architectureOf {
                "domain".group {
                    "UseCase".role { layout { "alpha" { fileConstraint("rule", check = check); "*.kt".file() } } }
                }
            }
        }

        "プロジェクトルートが見つからなければ failure として返す" {
            val treeWithoutRoot = fakeFileSystem(workingDirectory = "/repo/app") {
                "/repo" { "app" { "Main.kt"() } }
            }

            val result = shouldNotThrowAny { withFileConstraint(silentCheck()).process(FileConstraintCheck(), treeWithoutRoot) }

            result.exceptionOrNull().shouldBeInstanceOf<KatachiProjectRootNotFoundException>()
        }

        "制約が投げた AssertionError も failure として返す" {
            val assertion = AssertionError("the caller's own answer")

            val result = shouldNotThrowAny {
                withFileConstraint(throwing { assertion }).process(FileConstraintCheck(), repositoryOf { "alpha" { "A.kt"() } })
            }

            result.exceptionOrNull() shouldBeSameInstanceAs assertion
        }

        "致命的な例外は failure にせず投げる" {
            shouldThrow<StackOverflowError> {
                withFileConstraint(throwing { StackOverflowError() })
                    .process(FileConstraintCheck(), repositoryOf { "alpha" { "A.kt"() } })
            }
        }
    }
})
