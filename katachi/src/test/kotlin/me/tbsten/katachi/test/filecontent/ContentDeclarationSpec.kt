package me.tbsten.katachi.test.filecontent

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.KatachiGlobSyntaxException
import me.tbsten.katachi.filecontent.FileContentScope
import me.tbsten.katachi.filecontent.KatachiContentLineException
import me.tbsten.katachi.filecontent.KatachiContentPatternException
import me.tbsten.katachi.filecontent.internal.ContentLocation
import me.tbsten.katachi.filecontent.internal.ContentMember
import me.tbsten.katachi.filecontent.internal.ContentNode
import me.tbsten.katachi.filecontent.internal.ContentObject
import me.tbsten.katachi.filecontent.internal.ContentScalar
import me.tbsten.katachi.filecontent.internal.ContentScalarKind
import me.tbsten.katachi.filecontent.internal.ContentViolation
import me.tbsten.katachi.filecontent.internal.buildContentShape
import me.tbsten.katachi.filecontent.internal.checkContent

/** What a content block refuses where it is declared, and which line of it each violation names. */
class ContentDeclarationSpec : FreeSpec({
    val at = ContentLocation(1, 1)
    fun number(value: String) = ContentScalar(at, ContentScalarKind.Number, value)
    fun obj(vararg members: Pair<String, ContentNode>) =
        ContentObject(at, members.map { (key, value) -> ContentMember(key, at, value) })

    fun refusal(block: FileContentScope.() -> Unit): KatachiContentLineException =
        shouldThrow<KatachiContentLineException> { buildContentShape(block) }

    "壊れたパターンは宣言の時点で断り、core の glob の説明を添える" {
        val failure = shouldThrow<KatachiContentPatternException> { buildContentShape { allow("a{b") } }
        failure.pattern shouldBe "a{b"
        failure.cause.shouldBeInstanceOf<KatachiGlobSyntaxException>()
        failure.message shouldContain "The pattern \"a{b\" at ContentDeclarationSpec.kt:"
        failure.message shouldContain "Escape a literal *, ?, [, ], {, }, , or \\ with \\."
        shouldThrow<KatachiContentPatternException> { buildContentShape { allow("a") { string("[z-a]") } } }
        shouldThrow<KatachiContentPatternException> { buildContentShape { allow("") } }
    }

    "値の無い oneOf は断る" {
        refusal { allow("a") { oneOf() } }.line shouldBe "oneOf()"
    }

    "書いて空のままの { } は断る" {
        refusal { allow("a") { } }.line shouldBe "allow(\"a\") { }"
        refusal { required("a") { } }.line shouldBe "required(\"a\") { }"
        refusal { anythingElse { } }.line shouldBe "anythingElse { }"
        refusal { array { items { } } }.message shouldContain "Its { } is empty"
    }

    "1 つの block に 1 つの行を 2 回書くと断る" {
        refusal { anythingElse(); anythingElse { string() } }.line shouldBe "anythingElse"
        refusal { array { items { string() }; items { number() } } }.line shouldBe "items { }"
        refusal { array { }; array { } }.line shouldBe "array { }"
        refusal { anythingElse(); anythingElse() }.message shouldContain "written twice in one block (first at ContentDeclarationSpec.kt:"
    }

    "違反の Declared at は、その違反を決めた行になる" {
        lateinit var block: DeclarationSite
        lateinit var keyLine: DeclarationSite
        lateinit var inner: DeclarationSite
        fun violationsOf(root: ContentNode): List<ContentViolation> = checkContent(
            root,
            buildContentShape {
                block = DeclarationSite.capture()
                allow("n") { string() }.also { keyLine = DeclarationSite.capture() }
                required("o") { obj { allow("x") } }.also { inner = DeclarationSite.capture() }
            },
        )
        // A key nobody allowed: the line whose { } lists the keys, which for the top level is the block itself.
        val notAllowed = violationsOf(obj("o" to obj(), "z" to number("1"))).single()
        notAllowed.declaredAt?.lineNumber shouldBe block.lineNumber - 1
        notAllowed.howToFix.last().code shouldBe listOf("allow(\"z\")")
        // A value of the wrong shape: the key line.
        violationsOf(obj("n" to number("1"), "o" to obj())).single().declaredAt shouldBe keyLine
        // A missing key: the required line. A key nobody allowed inside obj { }: the line that wrote obj { }.
        violationsOf(obj()).single().declaredAt shouldBe inner
        violationsOf(obj("o" to obj("y" to number("1")))).single().declaredAt shouldBe inner
    }
})
