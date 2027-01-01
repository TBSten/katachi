package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe

/**
 * The context parameters, the backing field, the type parameters and the type of an extension property, however they are
 * written: over several lines, with a comment or an annotation inside, or next to a KDoc that mentions `context(...)`.
 */
class KonsistFactsDetailsSpec : FreeSpec({
    "context parameters は、名前と型だけを読む" {
        for ((source, expected) in CONTEXTS) {
            withClue(source) {
                detailsOf(source).contextParameters.map { "${it.name}: ${it.type}" } shouldBe expected
            }
        }
    }

    "backing field は、どこに書いても、修飾子が付いていても読む" {
        for ((source, expected) in BACKING_FIELDS) {
            withClue(source) {
                val property = detailsOf(source).property
                (property?.hasBackingField to property?.backingFieldType?.written) shouldBe expected
            }
        }
    }

    "拡張プロパティの型は、別の行に書いても、後ろにコメントがあっても、書いた型" {
        renderedFactsOf(
            "package com.example\n\nval A.a\n    : Int get() = 1\nval A.b:\n    Int get() = 1\nval A.c: Int // note\n    get() = 1\n",
        ) shouldBe listOf("val A.a: Int", "val A.b: Int", "val A.c: Int")
    }

    "型パラメータは、名前・修飾子・上限を分けて読む" {
        detailsOf("inline fun <reified T : Any, `in out`, K> f() where K : Comparable<K> {}").typeParameters.map { it.toString() } shouldBe
            listOf("reified T : Any", "in out", "K : Comparable<K>")
    }
})

private val CONTEXTS: List<Pair<String, List<String>>> = listOf(
    "context(logger: Logger, _: Clock) fun f() {}" to listOf("logger: Logger", "_: Clock"),
    "context(a: Map<String, (Int) -> Unit>, b: B,) fun f() {}" to listOf("a: Map<String, (Int) -> Unit>", "b: B"),
    "context(@Keep a: A) fun f() {}" to listOf("a: A"),
    "context(a: A /* x, y */, b: B) fun f() {}" to listOf("a: A", "b: B"),
    "/** /* nested */ context(z: Z) */\ncontext(a: A) fun f() {}" to listOf("a: A"),
    "/** /* nested */ context(z: Z) */\nfun f() {}" to emptyList(),
    "fun f() = context(logger) { 1 }" to emptyList(),
    "val f: context(Logger) () -> Unit = {}" to emptyList(),
    // Context receivers, which Konsist's API leaves out.
    "context(Logger) fun f() {}" to listOf("_: Logger"),
    "@Throws(IOException::class) context(Logger /* x, y */, Map<String, Int>) val f: Int get() = 1" to listOf("_: Logger", "_: Map<String, Int>"),
)

private val BACKING_FIELDS: List<Pair<String, Pair<Boolean, String?>>> = listOf(
    "val x: List<Int>\n    field = mutableListOf(1)" to (true to null),
    "val x: List<Int>\n    field: MutableList<Int> = mutableListOf(1)" to (true to "MutableList<Int>"),
    "val x: List<Int> field = mutableListOf(1)" to (true to null),
    "val x: List<Int>\n    private field = mutableListOf(1)" to (true to null),
    "val x: Int\n    field /* a */ : Number /* b */ = 1" to (true to "Number"),
    "var x: Int = 0\n    get() = field\n    set(value) {\n        field = value\n    }" to (false to null),
)

private fun detailsOf(source: String) = factsOf("package com.example\n\n$source\n").declarations.single().details
