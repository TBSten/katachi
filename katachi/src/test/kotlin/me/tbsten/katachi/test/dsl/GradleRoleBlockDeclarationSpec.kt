package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContainKey
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.DeclarationKind
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.KatachiDuplicateDeclarationException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.test.docs.documents

/** Declarations inside a Gradle Role's block. */
class GradleRoleBlockDeclarationSpec : FreeSpec({
    "block の中の宣言" - {
        "gradle { } の中で宣言した Role と group は katachi の Role の後に並ぶ" {
            val arch = architecture {
                gradle {
                    "Extra".role { layout { "extra.txt".file() } }
                    "Sub".group { "Nested".role { layout { "nested.txt".file() } } }
                    buildScript { fileConstraint("build", check = silent()) }
                }
            }

            // `allRoles` lists a group's own roles before those of its nested groups, so the
            // project's role sits after katachi's five direct ones and its nested group after the wrapper's.
            arch.allRoles.map { it.qualifiedName } shouldContainExactly listOf(
                "Gradle.SettingsScript",
                "Gradle.BuildScript",
                "Gradle.GradleProperties",
                "Gradle.VersionCatalog",
                "Gradle.DaemonJvmProperties",
                "Gradle.Extra",
                "Gradle.GradleWrapper.LauncherScript",
                "Gradle.GradleWrapper.WrapperJar",
                "Gradle.GradleWrapper.WrapperProperties",
                "Gradle.Sub.Nested",
            )
            arch.allGroups.map { it.qualifiedName } shouldContainExactly listOf("Gradle", "Gradle.GradleWrapper", "Gradle.Sub")
            arch.allGroups.single { it.qualifiedName == "Gradle" }.roles.map { it.name } shouldContainExactly
                listOf("SettingsScript", "BuildScript", "GradleProperties", "VersionCatalog", "DaemonJvmProperties", "Extra")
        }

        "gradle { } の中で宣言した Role の宣言位置は書いた行を指す" {
            val line = Throwable().stackTrace.first().lineNumber + 3
            val arch = architecture {
                gradle {
                    "Extra".role { layout { "extra.txt".file() } }
                }
            }

            arch.allRoles.single { it.qualifiedName == "Gradle.Extra" }.declaredAt shouldBe
                DeclarationSite("GradleRoleBlockDeclarationSpec.kt", line)
        }

        "gradle { } の中で katachi と同名の Role を書くと重複の例外になり、先に宣言したのは katachi 側" {
            val gradleLine = Throwable().stackTrace.first().lineNumber + 4
            var thrown: KatachiDuplicateDeclarationException? = null
            try {
                architecture {
                    gradle {
                        "BuildScript".role { layout { "build.gradle.kts".file() } }
                    }
                }
            } catch (failure: KatachiDuplicateDeclarationException) {
                thrown = failure
            }

            val failure = thrown.shouldNotBeNull()
            failure.kind shouldBe DeclarationKind.Role
            failure.name shouldBe "BuildScript"
            failure.firstDeclaredAt shouldBe DeclarationSite("GradleRoleBlockDeclarationSpec.kt", gradleLine)
            failure.declaredAt shouldBe DeclarationSite("GradleRoleBlockDeclarationSpec.kt", gradleLine + 1)
        }

        "gradle() を 2 回書くと Gradle group の重複の例外になる" {
            val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
                architecture {
                    gradle()
                    gradle { buildScript { fileConstraint("twice", check = silent()) } }
                }
            }
            thrown.kind shouldBe DeclarationKind.Group
            thrown.name shouldBe "Gradle"
        }

        "制約を足しても生成ドキュメントに Gradle のページは出ない" {
            val documents = architecture {
                gradle {
                    buildScript { fileConstraint("documented nowhere", check = silent()) }
                }
                "UseCase".role { layout { "src" / "*UseCase.kt".file() } }
            }.documents()

            documents shouldContainKey "README.md"
            documents.keys.filter { it.startsWith("Gradle") }.shouldBeEmpty()
            documents shouldNotContainKey "Gradle/README.md"
            documents.getValue("README.md") shouldNotContain "Gradle"
        }
    }
})
