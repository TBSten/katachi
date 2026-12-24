package me.tbsten.katachi.test.filecontent

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.filecontent.ArrayShapeScope
import me.tbsten.katachi.filecontent.KatachiContentLineException
import me.tbsten.katachi.filecontent.internal.ContentArray
import me.tbsten.katachi.filecontent.internal.ContentLocation
import me.tbsten.katachi.filecontent.internal.ContentScalar
import me.tbsten.katachi.filecontent.internal.ContentScalarKind
import me.tbsten.katachi.filecontent.internal.ContentViolation
import me.tbsten.katachi.filecontent.internal.buildContentShape
import me.tbsten.katachi.filecontent.internal.checkContent

/** `count(...)` of an array: the two spellings, the wording it shares with `ktFileContent { }`, and what is refused. */
class ContentCountSpec : FreeSpec({
    val at = ContentLocation(1, 1)
    fun arrayOf(size: Int) = ContentArray(at, List(size) { ContentScalar(at, ContentScalarKind.String, "x") })
    fun violations(size: Int, block: ArrayShapeScope.() -> Unit): List<ContentViolation> =
        checkContent(arrayOf(size), buildContentShape { array { items { string() }; block() } })

    fun refusal(block: ArrayShapeScope.() -> Unit): KatachiContentLineException =
        shouldThrow<KatachiContentLineException> { buildContentShape { array(block) } }

    "範囲の中の件数は違反にならない" {
        violations(1) { count(1..2) }.shouldBeEmpty()
        violations(2) { count(1..2) }.shouldBeEmpty()
        violations(7) { count(min = 2) }.shouldBeEmpty()
        violations(0) { count(max = 2) }.shouldBeEmpty()
    }

    "多すぎると Too many と Count を、ktFileContent と同じ文面で言う" {
        val violation = violations(3) { count(1..2) }.single()
        violation.reasons shouldBe listOf("Too many" to "elements", "Count" to "3 found, at most 2 allowed")
        violation.howToFix.map { it.text }.first() shouldBe "Remove 1 of them from the array at $"
        violation.howToFix.map { it.text }.last() shouldContain "Or raise the maximum of the count(...) at ContentCountSpec.kt:"
    }

    "少なすぎると Missing と Count を言う" {
        val violation = violations(0) { count(min = 2) }.single()
        violation.reasons shouldBe listOf("Missing" to "elements", "Count" to "0 found, at least 2 expected")
        violation.howToFix.map { it.text }.first() shouldBe "Add 2 more to the array at $"
    }

    "違反の Declared at は count を書いた行になる" {
        val violation = violations(3) { count(max = 2) }.single()
        violation.declaredAt?.fileName shouldBe "ContentCountSpec.kt"
    }

    "満たす件数が無い count は宣言の時点で断る" {
        refusal { count(5..2) }.line shouldBe "count(5..2)"
        refusal { count(-1..2) }.line shouldBe "count(-1..2)"
        refusal { count(min = 3, max = 1) }.line shouldBe "count(min = 3, max = 1)"
        refusal { count(max = 0) }.message shouldContain "No number satisfies it"
    }

    "下限も上限も無い count は宣言の時点で断る" {
        refusal { count() }.message shouldContain "with no bound it asks nothing"
    }

    "count を 2 回書くと宣言の時点で断る" {
        refusal { count(1..2); count(max = 3) }.message shouldContain "written twice in one block"
    }
})
