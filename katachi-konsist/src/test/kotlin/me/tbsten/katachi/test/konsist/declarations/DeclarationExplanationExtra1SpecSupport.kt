@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.internal.FileDeclarationsExplanation
import me.tbsten.katachi.konsist.declarations.KtFileContentScope

/** [body] as a file of package `com.example`: its first line is line 3. */
internal fun declarationExplanationKt(body: String): String = "package com.example\n\n" + body.trimIndent() + "\n"

/** Each top-level declaration as `<name> <verdict> [<rule text>, ...]`. */
internal fun FileDeclarationsExplanation.verdicts(): List<String> =
    declarations.map { "${it.name} ${it.verdict} ${it.rules.map { rule -> rule.text }}" }

/** One case of the table the invariant runs over: a source and the block it is checked against. */
internal class Case(val name: String, val source: String, val block: KtFileContentScope.() -> Unit)

/**
 * The cases of `DeclarationJudgeSpec`, `KtFileContentRequiredSpec` and the design's examples, as
 * sources and blocks: every rule of the judging, each once.
 */
internal val CASES: List<Case> = listOf(
    Case("禁止は許可より強い", declarationExplanationKt("class FooImpl")) { allow(`class`, "*"); not.allow(`class`, "*Impl") },
    Case("except", declarationExplanationKt("class DefaultImpl\nclass FooImpl")) { allow(`class`, "*"); not.allow(`class`, "*Impl").except("DefaultImpl") },
    Case("anythingElse", declarationExplanationKt("class Sample\nprivate fun helper() {}\nfun leak() {}")) { required(`class`, fileName); allow(private, anythingElse) },
    Case("禁止の行だけ", declarationExplanationKt("class Sample")) { not.allow(`class`, "*Impl") },
    Case("public", declarationExplanationKt("class A\nprivate class B")) { allow(public, `class`, "*") },
    Case("or", declarationExplanationKt("internal class A\nprivate class B\nclass C")) { allow(internal or private, `class`, "*") },
    Case("アノテーション", declarationExplanationKt("@A @B class X\n@A class Y")) { allow(annotated("A", "B"), `class`, "*") },
    Case("種類", declarationExplanationKt("class Sample")) { required(`interface`, fileName) },
    Case("メンバ", declarationExplanationKt("abstract class Sample : Base() {\n    private val a = 1\n    protected fun b() {}\n}")) { required(`class`, fileName) { } },
    Case("型", declarationExplanationKt("val name: String? = null")) { required(`val`, "name").type("String") },
    Case("引数", declarationExplanationKt("fun load(a: String, b: Int) {}\nfun save(x: Int) {}\nfun drop(x: Int) {}")) {
        required(`fun`, "load")("a: String", "b: Int")
        required(`fun`, "save")()
        required(`fun`, "drop")
    },
    Case("戻り値", declarationExplanationKt("fun onA() {}\nfun onB(): Unit {}\nfun onC() = Unit")) { allow(`fun`, "on*")().returns("Unit") },
    Case("親の型", declarationExplanationKt("class Sample : Repository<User>")) { required(`class`, fileName).superclass("Repository<Admin>") },
    Case("import だけ", declarationExplanationKt("class Anything\nfun whatever() {}")) { `import`("**") },
    Case("必須が足りない", declarationExplanationKt("interface Sample")) { required(`interface`, fileName); required(`class`, "Default$fileName").superclass(fileName) },
    Case("allow は無くてもよい", declarationExplanationKt("interface Sample")) { required(`interface`, fileName); allow(`class`, "Default$fileName"); allow(`object`, "*Factory") },
    Case("名前だけ当たる", declarationExplanationKt("class Sample")) { required(data, `class`, fileName) },
    Case("Found を添える", declarationExplanationKt("class Sample {\n    private fun invoke() {}\n}")) {
        required(`class`, fileName) { required(override, `fun`, "invoke"); allow(private, anythingElse) }
    },
    Case("入れ子のメンバ", declarationExplanationKt("class Sample {\n    class Mode {\n        fun next() {}\n    }\n}")) {
        required(`class`, fileName) { required(`class`, "Mode") { required(`fun`, "previous") } }
    },
    Case("ファイル直下とメンバの足りない", declarationExplanationKt("class Sample {\n}")) { required(`class`, fileName) { required(`val`, "state") }; required(`object`, "Keys") },
    Case("オーバーロード", declarationExplanationKt("fun load(a: String) {}\nfun load(a: Int) {}")) { required(`fun`, "load")("a: String") },
    Case("2 行に当たる", declarationExplanationKt("class Sample")) { allow(`class`, "*"); required(`class`, fileName) },
    Case("拡張関数", declarationExplanationKt("fun String.shout(): String = uppercase()")) { required(`fun`, "shout") },
    Case("typealias", declarationExplanationKt("typealias Id = String\nclass Sample")) { required(`class`, fileName) },
    Case("宣言なしのファイル", declarationExplanationKt("")) { required(`class`, fileName) },
    Case("package と import と宣言", declarationExplanationKt("import kotlin.math.max\n\nclass Sample\nobject Other")) {
        `package`("com.example")
        `import`("kotlin.**")
        required(`class`, fileName)
    },
)
