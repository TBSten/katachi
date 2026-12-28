@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.yaml

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentLocation
import me.tbsten.katachi.filecontent.internal.ContentObject
import me.tbsten.katachi.filecontent.internal.ContentParseResult
import me.tbsten.katachi.filecontent.internal.ContentScalar
import me.tbsten.katachi.filecontent.internal.ContentScalarKind
import me.tbsten.katachi.yaml.internal.parseYaml

class YamlParserSpec : FreeSpec({
    fun root(text: String) = parseYaml(text).shouldBeInstanceOf<ContentParseResult.Parsed>().root

    "key と値の位置を 1 始まりの行・桁で覚える" {
        val members = root(
            """
                a: 1
                b:
                  - x
            """.trimIndent(),
        ).shouldBeInstanceOf<ContentObject>().members
        members.map { it.key to it.keyLocation } shouldBe listOf("a" to ContentLocation(1, 1), "b" to ContentLocation(2, 1))
    }

    "YAML が読む型で scalar を分ける" {
        val values = root(
            """
                n: 80
                s: "80"
                b: true
                z: null
                t: yes
            """.trimIndent(),
        ).shouldBeInstanceOf<ContentObject>().members
            .associate { it.key to (it.value as ContentScalar).kind }
        values shouldBe mapOf(
            "n" to ContentScalarKind.Number,
            "s" to ContentScalarKind.String,
            "b" to ContentScalarKind.Boolean,
            "z" to ContentScalarKind.Null,
            "t" to ContentScalarKind.String,
        )
    }

    "alias と merge key は展開して読む" {
        val text = """
            base: &b
              host: h
            use:
              <<: *b
              port: 1
            plain: *b
        """.trimIndent()
        val members = root(text).shouldBeInstanceOf<ContentObject>().members
        members.first { it.key == "use" }.value.shouldBeInstanceOf<ContentObject>().members.map { it.key }.sorted() shouldBe listOf("host", "port")
        members.first { it.key == "plain" }.value.shouldBeInstanceOf<ContentObject>().members.map { it.key } shouldBe listOf("host")
    }

    "同じ key は 2 つとも残す" {
        root(
            """
                a: 1
                a: 2
            """.trimIndent(),
        ).shouldBeInstanceOf<ContentObject>().members.map { it.key } shouldBe listOf("a", "a")
    }

    "空のファイルは null 1 つ" {
        root("").shouldBeInstanceOf<ContentScalar>().kind shouldBe ContentScalarKind.Null
    }

    "壊れた YAML は構文エラーで、行がわかる" {
        val invalid = parseYaml(
            """
                a: [1, 2
                b: 3
            """.trimIndent(),
        ).shouldBeInstanceOf<ContentParseResult.Invalid>()
        (invalid.location?.line ?: 0) shouldBe invalid.location?.line
        (invalid.location != null) shouldBe true
    }

    "複数の document は、構文エラーではなく「読めない」と案内される" {
        val invalid = parseYaml(
            """
                a: 1
                ---
                b: 2
            """.trimIndent(),
        ).shouldBeInstanceOf<ContentParseResult.Invalid>()
        invalid.label shouldBe "Not supported"
        invalid.message shouldContain "several YAML documents"
        invalid.howToFix!! shouldContain "file of its own"
    }
})
