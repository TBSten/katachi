package me.tbsten.katachi.test.template

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.processor.process
import me.tbsten.katachi.template.DescribeTemplates
import me.tbsten.katachi.template.TemplateList
import me.tbsten.katachi.template.internal.templateListLines
import me.tbsten.katachi.test.check.architectureOf

private fun Architecture.list(): TemplateList =
    process(DescribeTemplates, DescribeTemplates.Args()).getOrThrow() as TemplateList

/** `DescribeTemplates` for template sets: the list, the detail, the JSON and the text. */
class TemplateSetDescribeSpec : FreeSpec({
    "一覧" - {
        "組が 0 個なら Template sets の見出しは出ない" {
            val arch = architectureOf { "a".group { "A".role { layout { "a" / "A.kt".file().template { "" } } } } }
            arch.list().templateSets shouldBe emptyList()
            templateListLines(arch.list()).none { it.startsWith("Template sets") } shouldBe true
        }

        "組は 1 個以上でテンプレートの後に並ぶ" {
            val lines = templateListLines(homeSet.list())
            val templatesAt = lines.indexOfFirst { it.endsWith("templates:") }
            val setsAt = lines.indexOfFirst { it.startsWith("Template sets (1)") }
            (templatesAt in 0 until setsAt) shouldBe true
            lines[setsAt + 1] shouldBe "  feature.NewFeature  新しい画面  --arg name --arg withState"
            lines[setsAt + 2] shouldBe "    members: feature.FeatureScreen, feature.FeatureViewModel"
        }

        "完全な指定・group 名・パラメータ名・メンバ（解いた後の指定）を運ぶ" {
            val summary = homeSet.list().templateSets.single()
            summary.templateSet shouldBe "feature.NewFeature"
            summary.name shouldBe "NewFeature"
            summary.title shouldBe "新しい画面"
            summary.groupName shouldBe "feature"
            summary.parameterNames shouldContainExactly listOf("name", "withState")
            summary.members shouldContainExactly listOf("feature.FeatureScreen", "feature.FeatureViewModel")
            summary.conflict shouldBe false
        }

        "メンバを group 抜きで書いても解いた後の完全な指定が並ぶ" {
            val arch = templateSetArchitecture {
                val name by stringParameter()
                template("FeatureScreen") { arg("name", name) }
            }
            arch.list().templateSets.single().members shouldContainExactly listOf("feature.FeatureScreen")
        }
    }
})
