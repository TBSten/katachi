package me.tbsten.katachi.test.filecontent

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.filecontent.FileContentScope
import me.tbsten.katachi.filecontent.internal.ContentArray
import me.tbsten.katachi.filecontent.internal.ContentLocation
import me.tbsten.katachi.filecontent.internal.ContentMember
import me.tbsten.katachi.filecontent.internal.ContentNode
import me.tbsten.katachi.filecontent.internal.ContentObject
import me.tbsten.katachi.filecontent.internal.ContentScalar
import me.tbsten.katachi.filecontent.internal.ContentScalarKind
import me.tbsten.katachi.filecontent.internal.buildContentShape
import me.tbsten.katachi.filecontent.internal.checkContent

/** The content check on hand-built trees, so it is held without any format's parser. */
class ContentCheckerSpec : FreeSpec({
    val at = ContentLocation(1, 1)
    fun text(value: String) = ContentScalar(at, ContentScalarKind.String, value)
    fun number(value: String) = ContentScalar(at, ContentScalarKind.Number, value)
    fun obj(vararg members: Pair<String, ContentNode>) =
        ContentObject(at, members.mapIndexed { index, (key, value) -> ContentMember(key, ContentLocation(index + 1, 1), value) })

    fun paths(root: ContentNode, block: FileContentScope.() -> Unit): List<String> =
        checkContent(root, buildContentShape(block)).map { it.path }

    "どの行も許さない key は違反になる" {
        paths(obj("a" to text("x"), "b" to text("y"))) { allow("a") } shouldBe listOf("$.b")
    }

    "required の key が無いと違反になる" {
        paths(obj()) { required("b") } shouldBe listOf("$")
    }

    "key のパターンは layout の key と同じ glob (* ? [abc] {a,b}) を読む" {
        paths(obj("devDependencies" to text("x"), "peerDependencies" to text("y"))) {
            allow("{dev,peer}Dependencies")
        }.shouldBeEmpty()
        paths(obj("v1" to text("x"), "v2" to text("y"), "v3" to text("z"))) { allow("v[12]") } shouldBe listOf("$.v3")
        paths(obj("v1" to text("x"), "v10" to text("y"))) { allow("v?") } shouldBe listOf("$.v10")
        paths(obj("a*" to text("x"), "ab" to text("y"))) { allow("a\\*") } shouldBe listOf("$.ab")
    }

    "値の型が違うと違反になる" {
        paths(obj("n" to number("1"))) { allow("n") { string() } } shouldBe listOf("$.n")
    }

    "配列の要素を検査する" {
        val root = obj("xs" to ContentArray(at, listOf(text("a"), number("2"), text("c"))))
        paths(root) { allow("xs") { array { items { string() }; count(1..5) } } } shouldBe listOf("$.xs[1]")
        paths(root) { allow("xs") { array() } } shouldBe listOf("$.xs[0]", "$.xs[1]", "$.xs[2]")
    }

    "同じ key が 2 回あると違反になる" {
        paths(obj("a" to text("x"), "a" to text("y"))) { allow("a") } shouldHaveSize 1
    }
})
