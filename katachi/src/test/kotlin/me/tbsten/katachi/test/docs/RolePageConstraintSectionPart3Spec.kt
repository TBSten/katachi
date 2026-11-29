package me.tbsten.katachi.test.docs

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.docs.internal.roleReferenceDocuments
import me.tbsten.katachi.dsl.FileConstraintExampleSource
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.test.dsl.files.fakeFileSystem

/** Continues [RolePageConstraintSectionSpec]. */
class RolePageConstraintSectionPart3Spec : FreeSpec({
    "例のファイル" - {
        "役割の example があれば、その名前の .kt と、ファイル名から分かる capture" {
            val recording = ExampleRecordingConstraint()
            val arch = architecture {
                "feature".group {
                    "ViewModel".role {
                        example("HomeViewModel", "the home screen")
                        fileConstraint(check = recording)
                        layout { "feature" / capture("feature") / "${capture("name")}ViewModel".ktFile() }
                    }
                }
            }

            arch.page("feature/ViewModel.md") shouldContain "## Example file\n\n`HomeViewModel.kt`"
            val example = recording.example.shouldNotBeNull()
            example.fileName shouldBe "HomeViewModel.kt"
            example.path.shouldBeNull()
            example.captureValues shouldBe mapOf("name" to "Home")
            example.source shouldBe FileConstraintExampleSource.RoleExample
        }

        "example に . があれば、そのままファイル名として読む" {
            val recording = ExampleRecordingConstraint()
            val arch = architecture {
                "domain".group {
                    "Platform".role {
                        example("Platform.android.kt")
                        fileConstraint(check = recording)
                        layout { "platform" / "*.kt".file() }
                    }
                }
            }

            arch.documents()
            recording.example.shouldNotBeNull().fileName shouldBe "Platform.android.kt"
        }

        "example が無く、プロジェクトに覆うファイルがあれば、最初のファイルとそのパスの capture" {
            val recording = ExampleRecordingConstraint()
            val arch = architecture {
                files = wholeTree()
                "feature".group {
                    "ViewModel".role {
                        fileConstraint(check = recording)
                        layout { "feature" / capture("feature") / "${capture("name")}ViewModel".ktFile() }
                    }
                }
            }
            val tree = fakeFileSystem("/repo") {
                "/repo" {
                    ".git" { "HEAD"() }
                    "feature/home" { "HomeViewModel.kt"() }
                }
            }

            arch.process(tree) { context -> roleReferenceDocuments(context) }

            val example = recording.example.shouldNotBeNull()
            example.fileName shouldBe "HomeViewModel.kt"
            example.path shouldBe "feature/home/HomeViewModel.kt"
            example.captureValues shouldBe mapOf("feature" to "home", "name" to "Home")
            example.source shouldBe FileConstraintExampleSource.MatchedFile
        }

        "example もプロジェクトも無ければ Sample.kt" {
            val recording = ExampleRecordingConstraint()
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint(check = recording)
                        layout { "useCase" / "*UseCase".ktFile() }
                    }
                }
            }

            // `documents()` builds the pages over a tree that throws on every read.
            arch.documents()

            val example = recording.example.shouldNotBeNull()
            example.fileName shouldBe "Sample.kt"
            example.path.shouldBeNull()
            example.captureValues shouldBe emptyMap()
            example.source shouldBe FileConstraintExampleSource.Placeholder
        }

        "節を書くときに例のファイルを読まなければ、プロジェクトは読まない" {
            val arch = architecture {
                "domain".group {
                    "UseCase".role {
                        fileConstraint(check = DescribedConstraint { context -> "## Names\n\n${context.captureNames}" })
                        layout { "useCase" / capture("name") / "*UseCase".ktFile() }
                    }
                }
            }

            // Over a tree that throws on every read: reaching the project would fail the spec.
            arch.page("domain/UseCase.md") shouldContain "## Names\n\n[name]"
        }
    }
})
