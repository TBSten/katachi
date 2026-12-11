package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe

/** The candidates for an annotation's fully qualified name, and names that need backquotes. */
class KonsistAnnotationFactsSpec : FreeSpec({
    "アノテーションの完全修飾名の候補" - {
        "単純名は、明示の import か alias があればそれだけ、無ければ star import・同じ package・既定の package から" {
            val annotation = factsOf(
                """
                package com.example

                import androidx.compose.runtime.Composable
                import other.Real as Preview
                import lib.*

                @Composable @Preview @JvmInline @Marker
                class X
                """.trimIndent(),
            ).declarations.single().annotations

            annotation.map { it.simpleName } shouldBe listOf("Composable", "Preview", "JvmInline", "Marker")
            annotation[0].qualifiedCandidates shouldBe setOf("androidx.compose.runtime.Composable")
            annotation[1].qualifiedCandidates shouldBe setOf("other.Real")
            annotation[2].qualifiedCandidates shouldContainAll setOf("kotlin.jvm.JvmInline", "lib.JvmInline", "com.example.JvmInline")
            annotation[3].qualifiedCandidates shouldContainAll setOf("com.example.Marker", "lib.Marker")
        }

        "明示の import が同じ package の名前を隠す" {
            judged("package com.example\n\nimport other.Marker\n\n@Marker\nclass Sample\n") {
                `package`("**")
                `import`("**")
                required(annotated("com.example.Marker"), `class`, fileName)
            }.size shouldBe 1
            judged("package com.example\n\nimport other.Marker\n\n@Marker\nclass Sample\n") {
                `package`("**")
                `import`("**")
                required(annotated("other.Marker"), `class`, fileName)
            } shouldBe emptyList()
        }

        "完全修飾名で書いたものは、その名前だけ。use-site target は外す" {
            val annotations = factsOf("package com.example\n\n@a.b.Marker\n@get:JvmName(\"x\")\nval y = 1\n").declarations.single().annotations
            annotations[0].qualifiedCandidates shouldBe setOf("a.b.Marker")
            annotations[1].simpleName shouldBe "JvmName"
        }
    }

    "名前は、識別子として読めなければバッククオートで囲んで出す" {
        renderedFactsOf("package com.example\n\nfun `load the data`() {}\n") shouldBe listOf("fun `load the data`()")
    }
})
