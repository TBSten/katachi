package me.tbsten.katachi.test.ide

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.FileConstraintRange
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.test.dsl.files.fakeFileSystem

/*
 * The synthetic definitions `DescribeDefinitionSpec` writes as JSON and the projects they are
 * walked over. `IdePluginDefinitionFixtureSpec` writes the IDE plugin's fixtures from the same
 * projects. The constraints are in DescribeDefinitionConstraintsSpecSupport, and the golden files
 * in DescribeDefinitionGoldenSpecSupport.
 */

/**
 * `basic`: a group with a templated role whose files sit in one directory, an `anyFile()` role with
 * a `DirectOnly` constraint, an ignored directory, and a root role with two required files.
 */
internal fun basicDefinition(): Architecture = architecture {
    files = wholeTree()
    "domain".group {
        title = "Domain"
        "UseCase".role {
            title = "Use case"
            summary = "One behaviour of a screen"
            layout {
                "core/domain/src/main/kotlin/useCase" {
                    description = "Behaviour for each screen"
                    "${capture("name")}UseCase.kt".file().template { "class ${captureValue("name")}UseCase\n" }
                    fileConstraint("does nothing", check = AcceptEverything)
                }
                "core/domain/build".ignore()
            }
        }
        "Model".role {
            documented = false
            layout {
                "core/domain/src/main/kotlin/model" {
                    anyFile()
                    "mapper" { "*Mapper.kt".file() }
                    fileConstraint("only the directory itself", scope = FileConstraintRange.DirectOnly, check = AcceptEverything)
                }
            }
            fileConstraint("the whole role", check = AcceptEverything)
        }
    }
    "RootBuild".role {
        layout {
            "settings.gradle.kts".file()
            "gradlew".file()
        }
    }
}

/** The project [basicDefinition] is walked over: one file of each kind, and one nothing declares. */
internal fun basicProject(): KatachiFileSystem = fakeFileSystem(workingDirectory = "/repo/architecture-test") {
    "/repo" {
        "gradlew"()
        "settings.gradle.kts"()
        "architecture-test" { "build.gradle.kts"() }
        "core/domain/src/main/kotlin/useCase" {
            "GetUserUseCase.kt"()
            "LogoutUseCase.kt"()
            "Helper.kt"()
        }
        "core/domain/src/main/kotlin/model" {
            "User.kt"()
            "mapper" { "UserMapper.kt"() }
        }
        "core/domain/build" { "output.txt"() }
    }
}

/** `modules`: a wildcard directory with a named capture, matched by the two modules that exist. */
internal fun modulesDefinition(): Architecture = architecture {
    files = wholeTree()
    "feature".group {
        "Screen".role {
            layout {
                "feature/${capture("feature")}" {
                    "src/main/kotlin" / "${capture("name")}Screen.kt".file().template(id = "screen", title = "Screen") {
                        "fun ${captureValue("name")}Screen() {}\n"
                    }
                }
            }
        }
    }
}

/** The project [modulesDefinition] is walked over. */
internal fun modulesProject(): KatachiFileSystem = fakeFileSystem(workingDirectory = "/repo/architecture-test") {
    "/repo" {
        "gradlew"()
        "architecture-test" { "build.gradle.kts"() }
        "feature/home" {
            "build.gradle.kts"()
            "src/main/kotlin" { "HomeScreen.kt"() }
        }
        "feature/settings" {
            "build.gradle.kts"()
            "src/main/kotlin" { "SettingsScreen.kt"() }
        }
    }
}

/** `explained`: one role whose constraint explains its declarations, one that does not, one that throws. */
internal fun explainedDefinition(): Architecture = architecture {
    files = wholeTree()
    "Service".role {
        layout {
            "src/service" {
                "*.kt".file()
                "*.md".file()
                fileConstraint("explains itself", check = ExplainByFileName)
                fileConstraint("does not", check = AcceptEverything)
            }
        }
    }
    "Thrower".role {
        layout {
            "src/thrower" { "*.kt".file() }
        }
        fileConstraint("throws", check = ExplainingThrows)
    }
}

/** The project [explainedDefinition] is walked over. */
internal fun explainedProject(): KatachiFileSystem = fakeFileSystem(workingDirectory = "/repo") {
    "/repo" {
        "gradlew"()
        "src/service" {
            "HealthService.kt"()
            "UserServiceBad.kt"()
            "Broken.kt"()
            "README.md"()
        }
        "src/thrower" { "Thrower.kt"() }
    }
}

/** A project with no `gradlew` and no `settings.gradle.kts`, so no root, so no walk. */
internal fun rootlessProject(): KatachiFileSystem = fakeFileSystem(workingDirectory = "/nowhere") {
    "/nowhere" { "README.md"() }
}
