package me.tbsten.katachi.test.template

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.pascalCase
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.processor.process
import me.tbsten.katachi.template.DescribeTemplates
import me.tbsten.katachi.template.TemplateSetArgKind
import me.tbsten.katachi.template.TemplateSetDetail
import me.tbsten.katachi.template.internal.templateSetDetailLines
import me.tbsten.katachi.test.check.architectureOf

private fun Architecture.detail(specifier: String = "feature.NewFeature"): TemplateSetDetail =
    process(DescribeTemplates, DescribeTemplates.Args(template = specifier)).getOrThrow() as TemplateSetDetail

/** The detail of a described template set. */
class TemplateSetDescribeDetailSpec : FreeSpec({
    "詳細" - {
        "組のパラメータは今のテンプレートと同じ規則でプレビューされる" {
            val detail = homeSet.detail()
            detail.parameters.map { it.name to it.previewValue } shouldContainExactly
                listOf("name" to "\${name}", "withState" to "true")
            detail.parameters.map { it.isRequired } shouldContainExactly listOf(true, false)
        }

        "メンバごとの arg と、組のパラメータそのままを渡した arg の parameter" {
            val members = homeSet.detail().members
            members.map { it.template } shouldContainExactly listOf("feature.FeatureScreen", "feature.FeatureViewModel")

            members[0].args.map { Triple(it.name, it.previewValue, it.parameter) } shouldContainExactly
                listOf(Triple("name", "\${name}", "name"))
            members[0].args.single().kind shouldBe TemplateSetArgKind.Capture

            // 式（`${name}Main`）と定数（3）は組のパラメータそのままではない。Boolean はそのまま渡している。
            members[1].args.map { Triple(it.name, it.previewValue, it.parameter) } shouldContainExactly listOf(
                Triple("name", "\${name}Main", null),
                Triple("withState", "true", "withState"),
                Triple("size", "3", null),
            )
            members[1].args.map { it.kind } shouldContainExactly
                listOf(TemplateSetArgKind.Capture, TemplateSetArgKind.Parameter, TemplateSetArgKind.Parameter)
        }

        "Boolean を反転して渡した arg は組のパラメータそのままとは言わない" {
            val arch = templateSetArchitecture {
                val withState by booleanParameter(default = true)
                template("feature.FeatureViewModel") {
                    arg("name", "X")
                    arg("withState", !withState)
                }
            }
            arch.detail().members.single().args.single { it.name == "withState" }.parameter shouldBe null
        }

        "組のパラメータと同じ値の定数を渡した arg は、組のパラメータそのままとは言わない" {
            val arch = templateSetArchitecture {
                val withState by booleanParameter(default = true)
                template("feature.FeatureViewModel") {
                    arg("name", "X")
                    arg("withState", true)
                }
                template("feature.Branchy") {
                    arg("name", "X")
                    arg("mode", withState.toString().let { BranchMode.Plain })
                }
            }
            val members = arch.detail().members
            members[0].args.single { it.name == "withState" }.parameter shouldBe null
            // withState は読まれているが、渡した値は withState から決まらない（常に Plain）。
            members[1].args.single { it.name == "mode" }.parameter shouldBe null
        }

        "Int と enum をそのまま渡した arg も parameter が付く" {
            val arch = templateSetArchitecture {
                val size by intParameter(default = 2)
                val mode by enumParameter(BranchMode.Plain)
                template("feature.Branchy") {
                    arg("name", "X")
                    arg("mode", mode)
                }
                template("feature.FeatureViewModel") {
                    arg("name", "X")
                    arg("size", size)
                }
            }
            val members = arch.detail().members
            members[0].args.single { it.name == "mode" }.parameter shouldBe "mode"
            members[1].args.single { it.name == "size" }.parameter shouldBe "size"
        }

        "パス: 素の capture は arg の値で埋め、渡されない capture はそのまま、pattern は宣言のまま" {
            val file = homeSet.detail().members[1].files.single()
            file.path shouldBe "feature/\${name}MainViewModel.kt"
            file.pattern shouldBe "feature/\${name}ViewModel.kt"
            file.captures shouldContainExactly listOf("name")
        }

        "arg の値が定数の capture はその値でパスが決まる" {
            val arch = templateSetArchitecture { template("feature.FeatureScreen") { arg("name", "Home") } }
            arch.detail().members.single().files.single().path shouldBe "feature/HomeScreen.kt"
        }

        "派生の capture は arg の値で埋めず <name.pascalCase> のまま、素の capture は埋める" {
            val arch = architectureOf {
                "feature".group {
                    "Derived".role {
                        layout {
                            "feature" / capture("name") / "${capture("name").pascalCase}Screen.kt".file().template { "" }
                        }
                    }
                    "NewFeature".templateSet { template("feature.Derived") { arg("name", "home") } }
                }
            }
            arch.detail().members.single().files.single().path shouldBe "feature/home/<name.pascalCase>Screen.kt"
        }

        "メンバの中身は arg の値で描かれる" {
            val content = homeSet.detail().members[1].files.single().content
            content shouldBe "vm \${name}Main state=true size=3"
        }

        "exampleCommand は capture へ渡る組のパラメータを <name> のスロットにする" {
            homeSet.detail().exampleCommand shouldBe
                "./gradlew katachiTemplate --arg template=feature.NewFeature --arg name=<name>"
        }

        "exampleCommand は capture へ渡らない必須の String を先頭大文字にする" {
            val arch = templateSetArchitecture {
                val name by stringParameter()
                val suffix by stringParameter()
                template("feature.FeatureTest") {
                    arg("name", name)
                    arg("suffix", suffix)
                }
            }
            arch.detail().exampleCommand shouldBe
                "./gradlew katachiTemplate --arg template=feature.NewFeature --arg name=<name> --arg suffix=Suffix"
        }

        "テキストはメンバごとの arg とファイルと Run it with を出す" {
            val text = templateSetDetailLines(homeSet.detail()).joinToString("\n")
            text shouldContain "Template set feature.NewFeature (新しい画面)"
            text shouldContain "member feature.FeatureViewModel"
            text shouldContain "  arg name <- \${name}Main"
            text shouldContain "feature/\${name}MainViewModel.kt"
            text shouldContain "Run it with"
        }

        "名前を group 抜きで指定しても組の詳細になる" {
            homeSet.detail("NewFeature").templateSet shouldBe "feature.NewFeature"
        }
    }
})
