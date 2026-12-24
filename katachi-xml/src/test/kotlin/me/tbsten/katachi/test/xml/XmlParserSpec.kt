@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.xml

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentLocation
import me.tbsten.katachi.xml.internal.XmlParseResult
import me.tbsten.katachi.xml.internal.parseXml

class XmlParserSpec : FreeSpec({
    fun root(text: String) = parseXml(text).shouldBeInstanceOf<XmlParseResult.Parsed>().root

    fun invalid(text: String) = parseXml(text).shouldBeInstanceOf<XmlParseResult.Invalid>()

    "要素・属性・子要素を、書かれた名前のまま、1 始まりの行・桁で覚える" {
        val manifest = root(
            """
            <manifest xmlns:android="x">
              <application android:name=".App"/>
            </manifest>
            """.trimIndent(),
        )
        manifest.name shouldBe "manifest"
        manifest.attributes.map { it.name } shouldBe listOf("xmlns:android")
        val application = manifest.children.single()
        application.name shouldBe "application"
        application.location shouldBe ContentLocation(2, 3)
        application.attributes.single().name shouldBe "android:name"
        application.attributes.single().value shouldBe ".App"
    }

    "定義済みの実体参照と文字参照を読み、CDATA はそのまま持つ" {
        root("<a>&lt;&amp;&#65;<![CDATA[<x>]]></a>").text shouldBe "<&A<x>"
    }

    "コメント・処理命令・BOM・宣言を読み飛ばす" {
        val text = "\uFEFF" + """
            <?xml version="1.0"?>
            <!-- c -->
            <a><!-- d --><b/></a>
        """.trimIndent()
        root(text).children.map { it.name } shouldBe listOf("b")
    }

    "DOCTYPE は読まない" {
        invalid("""<!DOCTYPE a SYSTEM "x.dtd"><a/>""").message shouldContain "DOCTYPE"
    }

    "閉じていない・名前の食い違う・属性が重複する XML は構文エラーになる" {
        invalid("<a><b></a>").message shouldContain "closes"
        invalid("<a>").message shouldContain "not closed"
        invalid("""<a x="1" x="2"/>""").message shouldContain "x"
        invalid("<a/><b/>").message shouldContain "after the root"
    }
})
