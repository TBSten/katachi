package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.check.internal.LayoutIndex
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.kotlin.ktFile

/** The nearby locations of [file], as `(role, directory, filePattern)`. */
private fun Architecture.nearbyOf(file: String): List<Triple<String, String, String?>> =
    LayoutIndex(flattenLayout()).nearbyOf(file).map { Triple(it.role.qualifiedName, it.directory, it.filePattern) }

/** The definition `ViolationReportSpec` prints the example block from. */
private fun domainDefinition(): Architecture = architectureOf {
    "domain".group {
        "UseCase".role { layout { "core/domain/useCase" / "*UseCase".ktFile() } }
        "Repository".role { layout { "core/domain/repository" / "*Repository".ktFile() } }
    }
}

/** Locations that are never offered as nearby, and the same list in validate's UnexpectedFile. */
class NearbyExclusionSpec : FreeSpec({
    "候補にならない置き場所" - {
        "ファイルの拡張子を受け取れない置き場所は候補にならない" {
            // Diagram is declared before UseCase in the very directory the file sits in: if
            // the extension were not looked at, it would tie with UseCase and come first.
            val definition = architectureOf {
                "docs".group {
                    "Diagram".role { layout { "core/domain/src/main/kotlin/com/example/sample/useCase" / "*.puml".file() } }
                }
                "domain".group {
                    "UseCase".role { layout { "core/domain/src/main/kotlin/com/example/sample/useCase" / "*UseCase".ktFile() } }
                }
                "build".group {
                    "Convention".role { layout { "core/domain" / "build.gradle.kts".file() } }
                }
            }

            definition.nearbyOf("core/domain/src/main/kotlin/com/example/sample/useCase/Notes.kt") shouldBe
                listOf(Triple("domain.UseCase", "core/domain/src/main/kotlin/com/example/sample/useCase", "*UseCase.kt"))
        }

        "拡張子の位置がワイルドカードの置き場所はどの拡張子も受ける" {
            val definition = featureDefinition {
                "docs".group {
                    "Changelog".role { layout { "feature" / "*" / "CHANGELOG".file() } }
                    "FeatureReadme".role { layout { "feature" / "*" / "README*".file() } }
                }
            }

            definition.nearbyOf("feature/home/README.md") shouldBe
                listOf(Triple("docs.FeatureReadme", "feature/home", "README*"))
        }

        "拡張子の無い名前だけの置き場所は拡張子の無いファイルだけ受ける" {
            val definition = architectureOf {
                "docs".group {
                    "License".role { layout { "feature" / "*" / "LICENSE".file() } }
                    "FeatureReadme".role { layout { "feature" / "*" / "README*".file() } }
                }
            }

            definition.nearbyOf("feature/home/NOTICE") shouldBe listOf(
                Triple("docs.License", "feature/home", "LICENSE"),
                Triple("docs.FeatureReadme", "feature/home", "README*"),
            )
            definition.nearbyOf("feature/home/NOTICE.txt") shouldBe
                listOf(Triple("docs.FeatureReadme", "feature/home", "README*"))
        }

        "module の糖衣と gradle() が足した build.gradle.kts の置き場所は候補にならない" {
            // Both sugars put `app/build.gradle.kts` next to the file, which would be the
            // nearest place of all; nobody wrote that line, so it is not offered.
            val definition = architectureOf {
                "app".group {
                    "Main".role { layout { "app" { "src/main/kotlin" / "*".ktFile() } } }
                }
                "build".group {
                    "Convention".role { layout { "app/conventions" / "*.gradle.kts".file() } }
                }
                gradle()
            }

            definition.nearbyOf("app/extra.gradle.kts") shouldBe
                listOf(Triple("build.Convention", "app/conventions", "*.gradle.kts"))
        }

        "先頭の階層を共有しない置き場所は候補にならない" {
            val definition = architectureOf {
                "app".group { "Main".role { layout { "app/src" / "*".ktFile() } } }
                "domain".group { "UseCase".role { layout { "core/domain/useCase" / "*UseCase".ktFile() } } }
            }

            definition.nearbyOf("core/domain/Foo.kt") shouldBe
                listOf(Triple("domain.UseCase", "core/domain/useCase", "*UseCase.kt"))
        }

        "ルート直下のファイルには候補が無い" {
            domainDefinition().nearbyOf("Stray.kt").shouldBeEmpty()
            domainDefinition().nearbyOf("core/Stray.kt") shouldBe listOf(
                Triple("domain.UseCase", "core/domain/useCase", "*UseCase.kt"),
                Triple("domain.Repository", "core/domain/repository", "*Repository.kt"),
            )
        }
    }

    "validate の UnexpectedFile にも同じ並びで載る" {
        val tree = repositoryOf {
            "core/domain" {
                "TokenRefresher.kt"()
                "useCase" { "GetUserUseCase.kt"() }
                "repository" { "UserRepository.kt"() }
            }
        }

        val unexpected = domainDefinition().validate(tree).filterIsInstance<UnexpectedFile>().single()

        unexpected.path shouldBe "core/domain/TokenRefresher.kt"
        unexpected.nearby.map { Triple(it.role.qualifiedName, it.directory, it.filePattern) } shouldBe listOf(
            Triple("domain.UseCase", "core/domain/useCase", "*UseCase.kt"),
            Triple("domain.Repository", "core/domain/repository", "*Repository.kt"),
        )
        unexpected.nearby.map { it.toString() } shouldBe listOf(
            "domain.UseCase -> core/domain/useCase/*UseCase.kt",
            "domain.Repository -> core/domain/repository/*Repository.kt",
        )
    }
})
