package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintRange
import me.tbsten.katachi.dsl.KatachiFileConstraintDirectOnlyWithoutDirectoryException
import me.tbsten.katachi.dsl.MetadataKey
import me.tbsten.katachi.dsl.MetadataScope
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.dsl.metadata

/** A word of this spec's own, the way a processor brings one in: written through [owner]. */
private val Owner: MetadataKey<String> = metadata()

private var MetadataScope.owner: String? by Owner

/** Continues [GradleRoleConstraintSpec]. */
class GradleRoleConstraintPart2Spec : FreeSpec({
    "hook と Role の対応" - {
        "8 つの hook はそれぞれ対応する Role に制約を付ける" {
            val arch = architecture {
                gradle {
                    launcherScript { fileConstraint("launcher", check = silent()) }
                    wrapperJar { fileConstraint("jar", check = silent()) }
                    wrapperProperties { fileConstraint("wrapper properties", check = silent()) }
                    settingsScript { fileConstraint("settings", check = silent()) }
                    buildScript { fileConstraint("build", check = silent()) }
                    gradleProperties { fileConstraint("properties", check = silent()) }
                    versionCatalog { fileConstraint("catalog", check = silent()) }
                    daemonJvmProperties { fileConstraint("daemon", check = silent()) }
                }
            }

            arch.declaredFileConstraints(moduleIndexOf("app")).associate { it.role.qualifiedName to it.name } shouldBe mapOf(
                "Gradle.GradleWrapper.LauncherScript" to "launcher",
                "Gradle.GradleWrapper.WrapperJar" to "jar",
                "Gradle.GradleWrapper.WrapperProperties" to "wrapper properties",
                "Gradle.SettingsScript" to "settings",
                "Gradle.BuildScript" to "build",
                "Gradle.GradleProperties" to "properties",
                "Gradle.VersionCatalog" to "catalog",
                "Gradle.DaemonJvmProperties" to "daemon",
            )
        }

        "同じ hook を 2 回書くと制約が書いた順に両方付く" {
            val arch = architecture {
                gradle {
                    buildScript { fileConstraint("a", check = silent()) }
                    buildScript { fileConstraint("b", check = silent()) }
                }
            }

            arch.declaredFileConstraints(moduleIndexOf("app")).map { it.name } shouldContainExactly listOf("a", "b")
        }

        "hook の中の制約の宣言位置は利用者が制約を書いた行を指す" {
            val line = Throwable().stackTrace.first().lineNumber + 4
            val arch = architecture {
                gradle {
                    buildScript {
                        fileConstraint("here", check = silent())
                    }
                }
            }

            arch.declaredFileConstraints(moduleIndexOf("app")).single().declaredAt shouldBe
                DeclarationSite("GradleRoleConstraintPart2Spec.kt", line)
        }

        "hook の中に書いた metadata はその Role に載る" {
            val arch = architecture {
                gradle {
                    buildScript { owner = "platform" }
                }
            }

            arch.allRoles.single { it.qualifiedName == "Gradle.BuildScript" }[Owner] shouldBe "platform"
            arch.allRoles.filterNot { it.qualifiedName == "Gradle.BuildScript" }.forEach { it[Owner].shouldBeNull() }
            arch.allGroups.forEach { it[Owner].shouldBeNull() }
        }

        "hook に DirectOnly の制約を書くと役割の直下と同じ例外になる" {
            shouldThrow<KatachiFileConstraintDirectOnlyWithoutDirectoryException> {
                architecture {
                    gradle {
                        buildScript { fileConstraint("direct", scope = FileConstraintRange.DirectOnly, check = silent()) }
                    }
                }
            }
        }
    }
})
