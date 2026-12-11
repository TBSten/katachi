package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.KatachiInvalidTemplateSetMemberException
import me.tbsten.katachi.dsl.KatachiInvalidTemplateSetMemberException.Problem
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.test.check.architectureOf

/** What a template set member that cannot be resolved reports: the line it was written on, and its text. */
class TemplateSetMemberProblemSpec : FreeSpec({
    fun definition(members: List<String>): Architecture = architectureOf {
        "data".group {
            "Repository".role { layout { "repository" / "Repository.kt".file().template("repository") { "// repo" } } }
            "Cache".role { layout { "cache" / "Cache.kt".file().template { "// cache" } } }
        }
        "ui".group {
            "Cache".role { layout { "uiCache" / "UiCache.kt".file().template { "// ui cache" } } }
        }
        "Combo".templateSet { members.forEach { template(it) } }
    }

    "宣言の行がメンバの template(...) の行を指す" {
        var line = 0
        val arch = architecture {
            "Role".role { layout { "role" / "Role.kt".file().template { "// role" } } }
            "Combo".templateSet {
                template("Role")
                line = Throwable().stackTrace.first().lineNumber + 1
                template("nope")
            }
        }

        val thrown = shouldThrow<KatachiInvalidTemplateSetMemberException> { arch.flattenLayout() }

        thrown.declaredAt.fileName shouldBe "TemplateSetMemberProblemSpec.kt"
        thrown.declaredAt.lineNumber shouldBe line
    }

    "Duplicate は 2 つ目のメンバの行を指し、1 つ目の行と当たったテンプレートを持つ" {
        var first = 0
        var second = 0
        val arch = architecture {
            "Repository".role { layout { "repository" / "Repository.kt".file().template { "// repo" } } }
            "Combo".templateSet {
                first = Throwable().stackTrace.first().lineNumber + 1
                template("Repository")
                second = Throwable().stackTrace.first().lineNumber + 1
                template("Repository")
            }
        }

        val thrown = shouldThrow<KatachiInvalidTemplateSetMemberException> { arch.flattenLayout() }

        thrown.problem shouldBe Problem.Duplicate
        thrown.declaredAt.lineNumber shouldBe second
        thrown.firstDeclaredAt!!.lineNumber shouldBe first
        thrown.candidates shouldContainExactly listOf("Repository")
        thrown.message!! shouldContain "names \"Repository\""
    }

    "別の綴りでの Duplicate の文面は、書いた綴りと当たったテンプレートの両方を出す" {
        val thrown = shouldThrow<KatachiInvalidTemplateSetMemberException> {
            definition(listOf("data.Repository.repository", "Repository.repository")).flattenLayout()
        }

        thrown.message!! shouldContain "member \"Repository.repository\""
        thrown.message!! shouldContain "names \"data.Repository.repository\""
    }

    "3 つの Problem の文面は英語の ASCII だけで、宣言位置を含み、最後の行が直し方になる" {
        val thrown = listOf(
            shouldThrow<KatachiInvalidTemplateSetMemberException> { definition(listOf("data.Missing")).flattenLayout() },
            shouldThrow<KatachiInvalidTemplateSetMemberException> { definition(listOf("Cache")).flattenLayout() },
            shouldThrow<KatachiInvalidTemplateSetMemberException> {
                definition(listOf("data.Cache", "data.Cache")).flattenLayout()
            },
        )

        thrown.map { it.problem } shouldContainExactly Problem.entries.toList()
        for (each in thrown) {
            val message = each.message.orEmpty()

            message.all { it.code in 0x20..0x7e || it == '\n' } shouldBe true
            message shouldContain "TemplateSetMemberProblemSpec.kt:"
            message shouldContain "\"Combo\""
            message.lines().size shouldBe 3
            message.lines().last().isNotBlank() shouldBe true
            message shouldNotContain "null"
        }
    }
})
