package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe

/** Annotations before `context(...)` and files that start with a BOM. */
class KonsistFactsContextAndBomSpec : FreeSpec({
    "context(...) の前のアノテーションを読み、行はアノテーションの行" - {
        "行を分けて書いたもの" {
            val facts = factsOf(
                "package com.example\n\nimport x.Keep\n\n/** Doc. */\n@Keep\n@Deprecated(\"a) b\")\ncontext(logger: Logger)\nprivate suspend fun load() {}\n",
            )
            val load = facts.declarations.single()
            renderedFactsOf(
                "package com.example\n\nimport x.Keep\n\n/** Doc. */\n@Keep\n@Deprecated(\"a) b\")\ncontext(logger: Logger)\nprivate suspend fun load() {}\n",
            ) shouldBe listOf("@Keep @Deprecated private suspend fun load()")
            load.line shouldBe 6
            load.annotations[0].qualifiedCandidates.contains("x.Keep") shouldBe true
        }

        "1 行に書いたもの・古い context receivers・クラスのメンバ" {
            val source = "package com.example\n\n@Keep context(Logger) fun f(x: Int) {}\n" +
                "class A {\n    @[Keep Other]\n    context(scope: Scope)\n    fun g() {}\n}\n"
            renderedFactsOf(source) shouldBe listOf(
                "@Keep fun f(x: Int)",
                "class A",
                "  @Keep @Other fun g()",
            )
            val facts = factsOf(source)
            facts.declarations.map { it.line } shouldBe listOf(3, 4)
            facts.declarations[1].members.orEmpty().single().line shouldBe 5
        }

        "アノテーションの無い context(...) は、context の行" {
            factsOf("package com.example\n\nfun a() = run(1)\ncontext(logger: Logger)\nfun f() {}\n").declarations.map { it.line } shouldBe
                listOf(3, 4)
        }

        "context と書いてあるだけで context(...) の無いファイルは、行もアノテーションも書いたまま" {
            val facts = factsOf(
                "package com.example\n\nval note = \"context\"\n@Keep\nval x = listOf(1)\nfun f() {}\n",
            )
            facts.declarations.map { it.line } shouldBe listOf(3, 4, 6)
            renderedFactsOf(
                "package com.example\n\nval note = \"context\"\n@Keep\nval x = listOf(1)\nfun f() {}\n",
            ) shouldBe listOf("val note", "@Keep val x", "fun f()")
        }
    }

    "BOM で始まるファイルの package と import を読む" {
        val facts = factsOf("﻿package com.example\n\nimport a.B\n\nclass A\n")
        facts.packageName shouldBe "com.example"
        facts.packageLine shouldBe 1
        facts.imports.map { it.path to it.line } shouldBe listOf("a.B" to 3)
        facts.declarations.single().line shouldBe 5
    }
})
