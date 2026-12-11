package me.tbsten.katachi.test.template

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.processor.internal.FakeArchitectureProcessContext
import me.tbsten.katachi.processor.process
import me.tbsten.katachi.dsl.KatachiInvalidTemplateParameterValueException
import me.tbsten.katachi.template.DescribeTemplates
import me.tbsten.katachi.template.KatachiAmbiguousTemplateException
import me.tbsten.katachi.template.KatachiInvalidTemplateSetArgException
import me.tbsten.katachi.template.KatachiInvalidTemplateSetArgException.Problem
import me.tbsten.katachi.template.KatachiUnknownTemplateException
import me.tbsten.katachi.template.TemplateList
import me.tbsten.katachi.template.TemplateSetDetail
import me.tbsten.katachi.template.internal.templateDescriptionJsonOf
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.dsl.files.fakeFileSystem

private fun emptyProject() = fakeFileSystem(workingDirectory = "/repo") { "/repo" { "gradlew"() } }

private fun Architecture.list(): TemplateList =
    process(DescribeTemplates, DescribeTemplates.Args()).getOrThrow() as TemplateList

private fun Architecture.detail(specifier: String = "feature.NewFeature"): TemplateSetDetail =
    process(DescribeTemplates, DescribeTemplates.Args(template = specifier)).getOrThrow() as TemplateSetDetail

/** Template sets that cannot be previewed, and how names are resolved. */
class TemplateSetDescribePreviewSpec : FreeSpec({
    "プレビューできない組" - {
        val unknownName = templateSetArchitecture { template("feature.FeatureScreen") { arg("typo", "x") } }
        val missing = templateSetArchitecture { template("feature.FeatureScreen") }
        val missingParameter = templateSetArchitecture {
            template("feature.FeatureTest") { arg("name", "X") }
            template("feature.FeatureScreen") { arg("name", "Y") }
        }

        "知らない名前を渡す組は一覧で conflict になり、詳細はその例外で落ちる" {
            unknownName.list().templateSets.single().conflict shouldBe true
            val thrown = shouldThrow<KatachiInvalidTemplateSetArgException> { unknownName.detail() }
            thrown.problem shouldBe Problem.UnknownName
            thrown.names shouldContainExactly listOf("typo")
        }

        "capture に値を渡さない組は Missing で落ちる" {
            missing.list().templateSets.single().conflict shouldBe true
            val thrown = shouldThrow<KatachiInvalidTemplateSetArgException> { missing.detail() }
            thrown.problem shouldBe Problem.Missing
            thrown.names shouldContainExactly listOf("name")
        }

        "既定値の無いパラメータをメンバに渡さない組も Missing で落ちる" {
            val thrown = shouldThrow<KatachiInvalidTemplateSetArgException> { missingParameter.detail() }
            thrown.problem shouldBe Problem.Missing
            thrown.member shouldBe "feature.FeatureTest"
            thrown.names shouldContainExactly listOf("suffix")
        }

        "読めない値を渡す組は InvalidValue で落ち、メンバの行と元の例外を運ぶ" {
            val arch = templateSetArchitecture {
                template("feature.FeatureViewModel") {
                    arg("name", "X")
                    arg("withState", "maybe")
                }
            }
            arch.list().templateSets.single().conflict shouldBe true
            val thrown = shouldThrow<KatachiInvalidTemplateSetArgException> { arch.detail() }
            thrown.problem shouldBe Problem.InvalidValue
            thrown.member shouldBe "feature.FeatureViewModel"
            thrown.names shouldContainExactly listOf("withState")
            thrown.values shouldBe mapOf("withState" to "maybe")
            thrown.declaredAt.fileName shouldBe "TemplateSetDescribePreviewSpec.kt"
            (thrown.cause is KatachiInvalidTemplateParameterValueException) shouldBe true
        }

        "読めない値が分岐を決めるメンバでは InvalidValue が Missing より先に出る" {
            // name（capture）も渡していないが、先に言うのは読めない mode の方。
            val arch = templateSetArchitecture { template("feature.Branchy") { arg("mode", "bogus") } }
            val thrown = shouldThrow<KatachiInvalidTemplateSetArgException> { arch.detail() }
            thrown.problem shouldBe Problem.InvalidValue
            thrown.names shouldContainExactly listOf("mode")
        }

        "メンバのブロックが落ちる組は一覧で conflict、詳細はその例外、JSON の詳細には出ない" {
            val arch = architectureOf {
                "feature".group {
                    "Boom".role {
                        layout { "feature" / "Boom.kt".file().template { error("boom") } }
                    }
                    "NewFeature".templateSet { template("feature.Boom") }
                }
            }
            arch.list().templateSets.single().conflict shouldBe true
            shouldThrow<IllegalStateException> { arch.detail() }.message shouldBe "boom"
            val json = templateDescriptionJsonOf(FakeArchitectureProcessContext(arch, DescribeTemplates.Args(), emptyProject()))
            json.templateSetDetails shouldBe emptyList()
        }

        "JSON の templateSetDetails には出ず、templateSets に conflict で残る" {
            val json = templateDescriptionJsonOf(FakeArchitectureProcessContext(unknownName, DescribeTemplates.Args(), emptyProject()))
            json.templateSets.single().conflict shouldBe true
            json.templateSetDetails shouldBe emptyList()
        }

        "壊れた組が 1 つあっても、他の組とテンプレートは一覧と JSON に出る" {
            val arch = brokenAndGood()
            val list = arch.list()
            list.templates.map { it.template } shouldContainExactly listOf("feature.FeatureScreen")
            list.templateSets.associate { it.name to it.conflict } shouldBe mapOf("Broken" to true, "Good" to false)
            val json = templateDescriptionJsonOf(FakeArchitectureProcessContext(arch, DescribeTemplates.Args(), emptyProject()))
            json.templateSetDetails.map { it.name } shouldContainExactly listOf("Good")
        }
    }

    "名前の解き方" - {
        "存在しない指定は Unknown で、宣言された組が一覧に載る" {
            val thrown = shouldThrow<KatachiUnknownTemplateException> { homeSet.detail("feature.Nope") }
            thrown.declaredTemplateSets shouldContainExactly listOf("feature.NewFeature")
        }

        "組とテンプレートの両方に当たる指定は Ambiguous" {
            val arch = architectureOf {
                "feature".group {
                    "Same".role { layout { "a" / "A.kt".file().template { "" } } }
                }
                "Same".templateSet { template("feature.Same") }
            }
            shouldThrow<KatachiAmbiguousTemplateException> { arch.detail("Same") }
        }
    }
})
