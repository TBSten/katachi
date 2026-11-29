
@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi

class DeclarationJudgeSpec : FreeSpec({
    "判定の順" - {
        "禁止は許可より強い" {
            judged(declarationJudgeKt("class FooImpl")) {
                `package`("**")
                allow(`class`, "*")
                not.allow(`class`, "*Impl")
            } shouldBe listOf("FooImpl (line 3) | Not allowed: class FooImpl | Prohibited by: not class *Impl")
        }

        "except で禁止から外したものは許可の行で通る" {
            judged(declarationJudgeKt("class DefaultImpl\nclass FooImpl")) {
                `package`("**")
                allow(`class`, "*")
                not.allow(`class`, "*Impl").except("DefaultImpl")
            } shouldBe listOf("FooImpl (line 4) | Not allowed: class FooImpl | Prohibited by: not class *Impl except DefaultImpl")
        }

        "どの行にも当たらなければ anythingElse で通る" {
            judged(declarationJudgeKt("class Sample\nprivate fun helper() {}\nfun leak() {}")) {
                `package`("**")
                required(`class`, fileName)
                allow(private, anythingElse)
            } shouldBe listOf("leak (line 5) | Not allowed: fun leak()")
        }

        "禁止の行だけを書いた種類は、禁止に当たらないものも違反" {
            judged(declarationJudgeKt("class Sample")) {
                `package`("**")
                not.allow(`class`, "*Impl")
            } shouldBe listOf("Sample (line 3) | Not allowed: class Sample")
        }
    }

    "修飾子とアノテーション" - {
        "public は何も書いていない宣言に当たり、private には当たらない" {
            judged(declarationJudgeKt("class A\nprivate class B")) {
                `package`("**")
                allow(public, `class`, "*")
            } shouldBe listOf(
                "B (line 4) | Not allowed: private class B",
            )
        }

        "書かなかった修飾子が付いていれば当たらず、余計な修飾子を言う" {
            judged(declarationJudgeKt("data class Sample(val id: Int)")) {
                `package`("**")
                required(`class`, fileName)
            } shouldBe listOf(
                "Sample (line 3) | Not allowed: data class Sample | Expected: class Sample | " +
                    "Differs in: modifiers (has data, which the line does not allow)",
            )
        }

        "or はどちらかでよい" {
            judged(declarationJudgeKt("internal class A\nprivate class B\nclass C")) {
                `package`("**")
                allow(internal or private, `class`, "*")
            } shouldBe listOf(
                "C (line 5) | Not allowed: class C",
            )
        }

        "アノテーションをいくつも書けば、すべて要る" {
            judged(declarationJudgeKt("@A @B class X\n@A class Y")) {
                `package`("**")
                allow(annotated("A", "B"), `class`, "*")
            } shouldBe listOf(
                "Y (line 4) | Not allowed: @A class Y",
            )
        }

        "完全修飾名のアノテーションは import から解決して当たる" {
            judged(declarationJudgeKt("import androidx.compose.runtime.Composable\n\n@Composable\nfun Sample() {}")) {
                `package`("**")
                `import`("**")
                required(annotated("androidx.compose.runtime.Composable"), `fun`, fileName)
            }.shouldBeEmpty()
        }

        "種類が違えば kind を言う" {
            judged(declarationJudgeKt("class Sample")) {
                `package`("**")
                required(`interface`, fileName)
            } shouldBe listOf(
                "Sample (line 3) | Not allowed: class Sample | Expected: interface Sample | Differs in: kind (is class, expected interface)",
            )
        }

        "名前に * を含む行は、種類の違う宣言を「名前が合う 1 件」にしない" {
            judged(declarationJudgeKt("interface Foo")) {
                `package`("**")
                allow(`class`, "*")
            } shouldBe listOf("Foo (line 3) | Not allowed: interface Foo")
        }

        "名前に * を含む行は、直し方に「Change the declaration to」も「Rename it to」も出さず、動かす・許す直し方になる" {
            declarationJudgeFixesOf(declarationJudgeKt("interface Foo")) {
                `package`("**")
                allow(`class`, "*")
            }.single().let { fixes ->
                fixes.none { it.startsWith("Change the declaration to") || it.startsWith("Rename it to") } shouldBe true
                fixes.first() shouldBe "Move it to a file of another role"
                fixes.size shouldBe 2
            }
        }

        "名前が * の行でも、修飾子の違いは直し方に出さず、動かす・許す直し方になる" {
            declarationJudgeFixesOf(declarationJudgeKt("class A\nprivate class B")) {
                `package`("**")
                allow(public, `class`, "*")
            }.single().let { fixes ->
                fixes.none { it.startsWith("Change the declaration to") } shouldBe true
                fixes shouldContain "Move it to a file of another role"
                fixes.any { it.startsWith("Allow it") } shouldBe true
            }
        }

        "名前が { } の選択肢の行は名前を 1 つずつ書いているので候補に残し、Change the declaration to を出す" {
            declarationJudgeFixesOf(declarationJudgeKt("interface HomeViewModel")) {
                `package`("**")
                allow(`class`, "{HomeViewModel,SettingsViewModel}")
            }.single().let { fixes ->
                fixes.any { it.startsWith("Change the declaration to") } shouldBe true
            }
        }

        "private・protected・override のメンバも数える" {
            judged(declarationJudgeKt("abstract class Sample : Base() {\n    private val a = 1\n    protected fun b() {}\n    override fun c() {}\n}")) {
                `package`("**")
                required(abstract, `class`, fileName) { }
            } shouldBe listOf(
                "Sample.a (line 4) | Not allowed: private val a in class Sample",
                "Sample.b (line 5) | Not allowed: protected fun b() in class Sample",
                "Sample.c (line 6) | Not allowed: override fun c() in class Sample",
            )
        }
    }
})
