package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.Documented
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.toolchain.kotlinToolchain
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.labels
import me.tbsten.katachi.test.check.repositoryOf

@OptIn(ExperimentalKatachiApi::class)
class KotlinToolchainGroupSpec : FreeSpec({
    "典型的な Kotlin Toolchain のプロジェクト" - {
        "kotlinToolchain() だけの定義で違反が出ない" {
            val project = repositoryOf {
                "kotlin"()
                "kotlin.bat"()
                "project.yaml"()
                "libs.versions.toml"()
                "common.module-template.yaml"()
                "app" { "module.yaml"() }
                "libs" { "core" { "module.yaml"() } }
                "build-plugins" {
                    "katachi" {
                        "module.yaml"()
                        "plugin.yaml"()
                    }
                }
            }
            architectureOf { kotlinToolchain() }.validate(project).labels().shouldBeEmpty()
        }

        "module.yaml 1 つだけのプロジェクト（project.yaml 無し）でも違反が出ない" {
            val project = repositoryOf {
                "kotlin"()
                "kotlin.bat"()
                "module.yaml"()
            }
            architectureOf { kotlinToolchain() }.validate(project).labels().shouldBeEmpty()
        }

        "カタログは gradle ディレクトリの中でもよい" {
            val project = repositoryOf {
                "kotlin"()
                "kotlin.bat"()
                "module.yaml"()
                "gradle" { "libs.versions.toml"() }
            }
            architectureOf { kotlinToolchain() }.validate(project).labels().shouldBeEmpty()
        }
    }

    "wrapper" - {
        "kotlin.bat が無いと MissingFile になる" {
            val project = repositoryOf {
                "kotlin"()
                "module.yaml"()
            }
            architectureOf { kotlinToolchain() }.validate(project).labels()
                .shouldContainExactly(listOf("[MissingFile] kotlin.bat"))
        }

        "requireWrapper = false なら wrapper が無くても違反が出ない" {
            val project = repositoryOf { "module.yaml"() }
            architectureOf { kotlinToolchain(requireWrapper = false) }.validate(project).labels().shouldBeEmpty()
        }
    }

    "block に書いた Role は KotlinToolchain グループの中に入る" {
        val architecture = architectureOf {
            kotlinToolchain {
                "Formatter".role { layout { ".editorconfig".file() } }
            }
        }
        val project = repositoryOf {
            "kotlin"()
            "kotlin.bat"()
            "module.yaml"()
            ".editorconfig"()
        }
        architecture.validate(project).labels().shouldBeEmpty()
        architecture.allRoles.map { it.qualifiedName } shouldContainExactly listOf(
            "KotlinToolchain.Wrapper",
            "KotlinToolchain.ProjectFile",
            "KotlinToolchain.ModuleFile",
            "KotlinToolchain.ModuleTemplate",
            "KotlinToolchain.PluginFile",
            "KotlinToolchain.VersionCatalog",
            "KotlinToolchain.Formatter",
        )
    }

    "katachi の Role はどれもドキュメントに出ない" {
        val architecture = architectureOf { kotlinToolchain() }
        architecture.allRoles.map { it[Documented] }.distinct() shouldBe listOf(false)
    }
})
