@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.json

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentLocation
import me.tbsten.katachi.filecontent.internal.ContentObject
import me.tbsten.katachi.filecontent.internal.ContentParseResult
import me.tbsten.katachi.json.internal.parseJson

class JsonParserSpec : FreeSpec({
    fun invalid(text: String): ContentParseResult.Invalid = parseJson(text).shouldBeInstanceOf<ContentParseResult.Invalid>()

    "key と値の位置を 1 始まりの行・桁で覚える" {
        val root = parseJson(
            """
                {
                  "a": [1, true],
                  "b": null
                }
            """.trimIndent(),
        ).shouldBeInstanceOf<ContentParseResult.Parsed>().root
        val members = root.shouldBeInstanceOf<ContentObject>().members
        members.map { it.key to it.keyLocation } shouldBe listOf("a" to ContentLocation(2, 3), "b" to ContentLocation(3, 3))
    }

    "コメント・末尾のカンマ・単引用符は構文エラー" {
        invalid("{ // c\n}").location?.line shouldBe 1
        invalid("[1, 2,]").message shouldBe "A trailing comma is not allowed in strict JSON: a value was expected"
        invalid("{\"a\": 1,}").message shouldBe "A trailing comma is not allowed in strict JSON: a member name in double quotes was expected"
        invalid("[1, // c\n2]").message shouldBe "Comments are not allowed in strict JSON: a value was expected"
        invalid("{ 'a': 1 }").message shouldBe "A member name in double quotes was expected"
    }

    "値のあとに残りがあると構文エラー" {
        invalid("{} {}").message shouldBe "Unexpected '{' after the end of the value"
    }

    "数値・エスケープ・BOM を読む" {
        parseJson("\uFEFF[-1.5e+3, 0, \"\\u0041\\n\"]").shouldBeInstanceOf<ContentParseResult.Parsed>()
        invalid("[01]").location?.column shouldBe 3
        invalid("[\"a\nb\"]").message shouldBe "A control character must be escaped inside a string"
    }
})
