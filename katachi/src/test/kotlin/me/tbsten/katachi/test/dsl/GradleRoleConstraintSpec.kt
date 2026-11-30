package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.dsl.metadata
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.labels
import me.tbsten.katachi.test.check.repositoryOf

/**
 * The hooks of `gradle { }`: a constraint or a metadata value written on one of the roles
 * `gradle()` declares, through `buildScript { }` and its seven siblings.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.dsl` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまう。
 */
class GradleRoleConstraintSpec : FreeSpec({
    "制約が受け取るファイル" - {
        "buildScript { } の制約は全モジュールの build.gradle.kts を subject.files に受け取る" {
            val received = mutableListOf<String>()
            val arch = architectureOf {
                gradle {
                    buildScript {
                        fileConstraint("records") { subject ->
                            received += subject.files
                            emptyList()
                        }
                    }
                }
            }

            arch.validate(gradleRoleConstraintKotlinDslBuild(), FileConstraintCheck()).labels().shouldBeEmpty()
            received.sorted() shouldContainExactly listOf(
                "app/build.gradle.kts",
                "build.gradle.kts",
                "core/data/build.gradle.kts",
            )
        }

        "buildScript { } の制約は Groovy の build.gradle も受け取る" {
            val groovyBuild = repositoryOf {
                "settings.gradle"()
                "build.gradle"()
                "gradlew"()
                "gradlew.bat"()
                "gradle" {
                    "wrapper" {
                        "gradle-wrapper.jar"()
                        "gradle-wrapper.properties"()
                    }
                }
                "app" { "build.gradle"() }
            }
            val received = mutableListOf<String>()
            val arch = architectureOf {
                gradle {
                    buildScript {
                        fileConstraint("records") { subject ->
                            received += subject.files
                            emptyList()
                        }
                    }
                }
            }

            arch.validate(groovyBuild, FileConstraintCheck()).labels().shouldBeEmpty()
            received.sorted() shouldContainExactly listOf("app/build.gradle", "build.gradle")
        }

        "buildScript { } の制約が返した失敗は Gradle.BuildScript の UnsatisfiedFileConstraint になる" {
            val arch = architectureOf {
                gradle {
                    buildScript {
                        fileConstraint("no app script") { subject ->
                            subject.files.filter { it == "app/build.gradle.kts" }.map { FileConstraintFailure(it) }
                        }
                    }
                }
            }

            val violations = arch.validate(gradleRoleConstraintKotlinDslBuild(), FileConstraintCheck())
            violations.labels() shouldContainExactly listOf("[UnsatisfiedFileConstraint] app/build.gradle.kts")
            violations.report() shouldContain "Role: Gradle.BuildScript / FileConstraint: \"no app script\""
        }

        "FileConstraintCheck を渡さないと hook の制約は NotEvaluated として報告される" {
            val arch = architectureOf {
                gradle {
                    buildScript { fileConstraint("never run", check = silent()) }
                }
            }

            val unchecked = arch.validate(gradleRoleConstraintKotlinDslBuild()).filterIsInstance<UncheckedFileConstraint>()
            unchecked.map { it.role.qualifiedName to it.constraintName } shouldBe listOf("Gradle.BuildScript" to "never run")
            unchecked.single().reason shouldBe UncheckedFileConstraintReason.NotEvaluated
        }
    }
})
