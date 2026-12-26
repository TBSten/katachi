package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.check.AmbiguousLayout
import me.tbsten.katachi.check.MissingFile
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.labels
import me.tbsten.katachi.test.check.repositoryOf

class GradleGroupSpec : FreeSpec({
    "典型的な Gradle プロジェクト" - {
        "gradle() だけの定義で違反が出ない" {
            architectureOf { gradle() }.validate(kotlinDslBuild()).labels().shouldBeEmpty()
        }

        "Groovy DSL のビルドでも違反が出ない" {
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
            architectureOf { gradle() }.validate(groovyBuild).labels().shouldBeEmpty()
        }

        "libs 以外の名前のカタログも、複数のカタログも許可される" {
            val build = kotlinDslBuild { "gradle" { "sample.versions.toml"() } }
            architectureOf { gradle() }.validate(build).labels().shouldBeEmpty()
        }

        "ルートにビルドスクリプトが無いプロジェクトでも違反が出ない" {
            val build = repositoryOf {
                "settings.gradle.kts"()
                "gradlew"()
                "gradlew.bat"()
                "gradle" {
                    "wrapper" {
                        "gradle-wrapper.jar"()
                        "gradle-wrapper.properties"()
                    }
                }
                "app" { "build.gradle.kts"() }
            }
            architectureOf { gradle() }.validate(build).labels().shouldBeEmpty()
        }

        "モジュールの中身を言う役割と並べても、ビルドスクリプトが重複の警告にならない" {
            val build = kotlinDslBuild {
                "app" { "src/main/kotlin" { "Main.kt"() } }
            }
            architectureOf {
                gradle()
                "App".role { layout { "app" { mainSourceSet / kotlin / "Main".ktFile() } } }
            }.validate(build).labels().shouldBeEmpty()
        }

        "手書きの Role が build.gradle.kts を宣言すると BuildScript との AmbiguousLayout になる" {
            // The build script is BuildScript's own declaration, not a line the module sugar left
            // behind, so a second role claiming it is the same ambiguity any two roles sharing a path are.
            val ambiguous = architectureOf {
                gradle()
                "Hand".role { layout { "app/build.gradle.kts".file() } }
            }.validate(kotlinDslBuild()).filterIsInstance<AmbiguousLayout>()

            ambiguous.map { it.path } shouldBe listOf("app/build.gradle.kts")
            ambiguous.single().claims.map { it.role.qualifiedName }.sorted() shouldBe listOf("Gradle.BuildScript", "Hand")
        }
    }

    "余計なファイル" - {
        "gradle ディレクトリに宣言外のファイルがあると弾かれる" {
            val build = kotlinDslBuild { "gradle" { "init.gradle"() } }
            architectureOf { gradle() }.validate(build).labels() shouldBe
                listOf("[UnexpectedFile] gradle/init.gradle")
        }

        "モジュールの中身は gradle() では許可されない" {
            val build = kotlinDslBuild { "app" { "src/main/kotlin" { "Main.kt"() } } }
            architectureOf { gradle() }.validate(build).labels() shouldBe
                listOf("[UnexpectedDirectory] app/src")
        }

        "buildSrc は宣言しないので弾かれる" {
            val build = kotlinDslBuild { "buildSrc" { "build.gradle.kts"() } }
            architectureOf { gradle() }.validate(build).labels() shouldBe
                listOf("[UnexpectedDirectory] buildSrc")
        }

        "block で足した役割はそのファイルを許可する" {
            val build = kotlinDslBuild { "gradle" { "verification-metadata.xml"() } }
            architectureOf {
                gradle {
                    "DependencyVerification".role {
                        documented = false
                        layout { "gradle/verification-metadata.xml".file() }
                    }
                }
            }.validate(build).labels().shouldBeEmpty()
        }

        "daemon JVM toolchain の設定ファイル（Gradle 8.8 以降）は gradle() が許可する" {
            val build = kotlinDslBuild { "gradle" { "gradle-daemon-jvm.properties"() } }
            architectureOf { gradle() }.validate(build).labels().shouldBeEmpty()
        }
    }

    "無いファイル" - {
        "wrapper のファイルは必須で、無いと Missing になる" {
            val build = repositoryOf {
                "settings.gradle.kts"()
                "gradlew"()
                "gradle" { "wrapper" { "gradle-wrapper.properties"() } }
            }
            architectureOf { gradle() }.validate(build).labels() shouldContainExactly listOf(
                "[MissingFile] gradlew.bat",
                "[MissingFile] gradle/wrapper/gradle-wrapper.jar",
            )
        }

        "requireWrapper = false なら wrapper が無くても違反が出ず、あれば許可される" {
            val withoutWrapper = repositoryOf { "settings.gradle.kts"() }
            val withPart = repositoryOf {
                "settings.gradle.kts"()
                "gradlew"()
            }
            architectureOf { gradle(requireWrapper = false) }.validate(withoutWrapper).labels().shouldBeEmpty()
            architectureOf { gradle(requireWrapper = false) }.validate(withPart).labels().shouldBeEmpty()
        }

        "wrapper の Missing の直し方は、宣言を消すではなく gradle wrapper と requireWrapper = false を案内する" {
            val report = architectureOf { gradle() }.validate(repositoryOf { "settings.gradle.kts"() }).report()

            report shouldContain "Run `gradle wrapper` to write the wrapper files"
            report shouldContain "write gradle(requireWrapper = false) at GradleGroupSpec.kt:"
            report shouldNotContain "remove the declaration"
        }

        "settings・gradle.properties・カタログは無くても違反にならない" {
            val build = repositoryOf {
                "build.gradle.kts"()
                "gradlew"()
                "gradlew.bat"()
                "gradle" {
                    "wrapper" {
                        "gradle-wrapper.jar"()
                        "gradle-wrapper.properties"()
                    }
                }
            }
            architectureOf { gradle() }.validate(build).labels().shouldBeEmpty()
        }

        "group・役割・Missing の宣言位置は、どれも gradle() を呼んだ行を指す" {
            val line = Throwable().stackTrace.first().lineNumber + 1
            val arch = architectureOf { gradle() }
            val missing = arch.validate(repositoryOf { "settings.gradle.kts"() })
                .filterIsInstance<MissingFile>()
            missing.map { it.declaredAt }.distinct() shouldBe
                listOf(DeclarationSite("GradleGroupSpec.kt", line))
            // The group and every role gradle() declares are written inside katachi, so the
            // first frame outside katachi -- the call -- is the one place they all point at.
            (arch.allGroups.map { it.declaredAt } + arch.allRoles.map { it.declaredAt }).distinct() shouldBe
                listOf(DeclarationSite("GradleGroupSpec.kt", line))
        }
    }
})
