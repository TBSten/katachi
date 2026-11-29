package me.tbsten.katachi.test.check

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.check.AmbiguousLayout
import me.tbsten.katachi.check.internal.assert
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.kotlin.ktFile

/**
 * [AmbiguousLayout] wired through the real check: `ArchitectureProcessContext.declaredEntries`,
 * `LayoutCheck`, `validate()` and `assert()` together, against a fake file system.
 * `AmbiguousLayoutSpec` covers the detector's own rule in isolation.
 */
class AmbiguousLayoutCheckSpec : FreeSpec({
    "同じ glob を2つの役割が書くと Warning が1件になり assert() は落ちない" {
        val definition = architectureOf {
            "group".group {
                "RoleA".role { layout { ".gitignore".file() } }
                "RoleB".role { layout { ".gitignore".file() } }
            }
        }
        val tree = repositoryOf { ".gitignore"() }

        val printed = capturingStandardError {
            shouldNotThrowAny { definition.assert(tree) }
        }

        printed shouldContain "[AmbiguousLayout] file:///repo/.gitignore"
        val warnings = definition.validate(tree).filterIsInstance<AmbiguousLayout>()
        warnings.map { it.path } shouldBe listOf(".gitignore")
        // The walk finds the same two roles on the real `.gitignore`, and that group is
        // dropped rather than printed as a second block about the same two lines.
        warnings.single().overlappingFiles.shouldBeEmpty()
    }

    "\"feature/*\" { } を2役割が書くと、実在するモジュール数によらず警告は1件" {
        val definition = architectureOf {
            "group".group {
                "RoleA".role { layout { "feature/*" { "Screen".ktFile() } } }
                "RoleB".role { layout { "feature/*" { "Screen".ktFile() } } }
            }
        }
        val tree = repositoryOf {
            "build.gradle.kts"()
            "settings.gradle.kts"()
            "feature" {
                "home" { "build.gradle.kts"(); "Screen.kt"() }
                "settings" { "build.gradle.kts"(); "Screen.kt"() }
                "debugMenu" { "build.gradle.kts"(); "Screen.kt"() }
            }
        }

        definition.validate(tree).filterIsInstance<AmbiguousLayout>().map { it.path } shouldBe
            listOf("feature/*/Screen.kt")
    }

    "2つの役割が同じディレクトリを開いても、別のファイルを書いていれば警告は出ない" {
        val definition = architectureOf {
            "group".group {
                "RoleA".role { layout { "app" { "Foo".ktFile() } } }
                "RoleB".role { layout { "app" { "Bar".ktFile() } } }
            }
        }
        val tree = repositoryOf {
            "app" { "Foo.kt"(); "Bar.kt"() }
        }

        // The directory is opened by both roles, but no file pattern is: there is no overlap,
        // textually or on the files the walk actually reached.
        definition.validate(tree).filterIsInstance<AmbiguousLayout>().shouldBeEmpty()
    }

    "実ファイル単位" - {
        "違う pattern が同じ実ファイルを掴むと警告が出る" {
            val definition = architectureOf {
                "ui".group {
                    "Component".role { layout { "home" { "*".ktFile() } } }
                    "ViewModel".role { layout { "home" { "*ViewModel".ktFile() } } }
                }
            }
            val tree = repositoryOf { "home" { "HomeScreen.kt"(); "HomeViewModel.kt"() } }

            val warnings = definition.validate(tree).filterIsInstance<AmbiguousLayout>()

            warnings.map { it.path } shouldBe listOf("home/HomeViewModel.kt")
            warnings.single().claims.map { it.role.qualifiedName } shouldBe
                listOf("ui.Component", "ui.ViewModel")
        }

        "重なったファイルが何件あっても警告は1件で、overlappingFiles が全部を持つ" {
            val definition = architectureOf {
                "ui".group {
                    "Component".role { layout { "*" { "*".ktFile() } } }
                    "ViewModel".role { layout { "*" { "*ViewModel".ktFile() } } }
                }
            }
            val tree = repositoryOf {
                "home" { "HomeScreen.kt"(); "HomeViewModel.kt"() }
                "search" { "SearchViewModel.kt"() }
                "topic" { "TopicViewModel.kt"() }
            }

            val warnings = definition.validate(tree).filterIsInstance<AmbiguousLayout>()

            warnings.map { it.path } shouldBe listOf("home/HomeViewModel.kt")
            warnings.single().overlappingFiles shouldBe listOf(
                "home/HomeViewModel.kt",
                "search/SearchViewModel.kt",
                "topic/TopicViewModel.kt",
            )
        }

        "文字列一致で既に報告された役割の組は、別のファイルで重なっても2件目にならない" {
            val definition = architectureOf {
                "group".group {
                    "RoleA".role { layout { "docs" / "README.md".file(); "src" { "*".ktFile() } } }
                    "RoleB".role { layout { "docs" / "README.md".file(); "src" { "*Spec".ktFile() } } }
                }
            }
            val tree = repositoryOf {
                "docs" { "README.md"() }
                "src" { "Foo.kt"(); "FooSpec.kt"() }
            }

            val warnings = definition.validate(tree).filterIsInstance<AmbiguousLayout>()

            warnings.map { it.path } shouldBe listOf("docs/README.md")
        }

        "ignore() したディレクトリは歩かれないので、ファイル単位の重なりも出ない" {
            val definition = architectureOf {
                "group".group {
                    "RoleA".role { layout { "secrets".ignore() } }
                    "RoleB".role { layout { "secrets" { "*.txt".file() } } }
                }
            }
            val tree = repositoryOf { "secrets" { "token.txt"() } }

            definition.validate(tree).filterIsInstance<AmbiguousLayout>().shouldBeEmpty()
        }

        "anyFile() も claim なので file() と重なる" {
            val definition = architectureOf {
                "build".group {
                    "Open".role { layout { "generated" { anyFile() } } }
                    "Kotlin".role { layout { "generated" { "*".ktFile() } } }
                }
            }
            val tree = repositoryOf { "generated" { "Api.kt"() } }

            definition.validate(tree).filterIsInstance<AmbiguousLayout>().map { it.path } shouldBe
                listOf("generated/Api.kt")
        }
    }
})
