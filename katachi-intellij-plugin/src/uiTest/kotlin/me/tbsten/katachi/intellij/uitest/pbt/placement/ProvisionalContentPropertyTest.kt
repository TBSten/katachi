package me.tbsten.katachi.intellij.uitest.pbt.placement

import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.data.gradle.GradleTaskInvocation
import me.tbsten.katachi.intellij.data.placement.EmptyFileRule
import me.tbsten.katachi.intellij.data.placement.ProvisionalContent
import me.tbsten.katachi.intellij.data.placement.generateCommandOf
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.presentation.OnExistingChoice
import me.tbsten.katachi.intellij.data.generate.templateArgsOf
import me.tbsten.katachi.intellij.data.generate.templateInvocationOf
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.row
import me.tbsten.katachi.intellij.testing.rowsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The provisional content and the empty-file rule over generated values: whatever the values hold
 * (`*` `/`, `-->`, quotes, `$`, backquotes, line breaks, Japanese), a provisional content stays inside
 * its comments and is empty; the command splits back into the arguments it came from; and the
 * scan of a big input stops at the first content line.
 */
class ProvisionalContentPropertyTest : ProvisionalContentPropertyTestBase() {
    @Test
    fun `どの値でもコメントを書ける拡張子の仮の中身はコメントとpackage行だけで空に当たる`() {
        runBlocking {
            checkAll(config(), fileNameArb, valueArb, valueArb, packageArb) { fileName, notice, command, packageName ->
                val content = ProvisionalContent.of(fileName, command, notice, packageName)
                val marker = markerOf(fileName)
                if (marker == null) {
                    assertEquals(fileName, "", content)
                    return@checkAll
                }
                val label = "$fileName / notice=$notice / command=$command / package=$packageName"
                assertTrue("$label\n$content", EmptyFileRule.isEmpty(content, fileName))
                assertTrue(label, content.endsWith("\n"))
                assertFalse(label, content.any { it == '\r' || it == '\u0085' || it == '\u2028' || it == '\u2029' })
                if (marker == "//") assertFalse("a Java unicode escape could end the comment: $label", "\\u" in content)
                var lines = content.removeSuffix("\n").split("\n")
                val validPackage = packageName != null && Regex("[\\p{L}_][\\p{L}\\p{N}_]*(\\.[\\p{L}_][\\p{L}\\p{N}_]*)*").matches(packageName)
                val ext = fileName.substringAfterLast('.').lowercase()
                val expectsPackage = validPackage && (ext == "kt" || ext == "java")
                if (expectsPackage) {
                    assertEquals(label, "package $packageName" + if (ext == "java") ";" else "", lines[0])
                    assertEquals(label, "", lines[1])
                    lines = lines.drop(2)
                } else {
                    assertFalse(label, lines.first().startsWith("package"))
                }
                assertTrue(label, lines.isNotEmpty())
                for (line in lines) {
                    when (marker) {
                        "<!--" -> {
                            assertTrue("$label: $line", line.startsWith("<!-- ") && line.endsWith(" -->"))
                            assertFalse("$label: $line", "--" in line.removePrefix("<!--").removeSuffix("-->"))
                        }
                        else -> assertTrue("$label: $line", line == marker || line.startsWith("$marker "))
                    }
                }
            }
        }
    }

    @Test
    fun `仮の中身はそのままなら仮のままで1文字挿入削除置換すれば違う`() {
        runBlocking {
            val edit = arbitrary {
                Triple(Arb.int(0..3).bind(), Arb.int(0..10_000).bind(), Arb.element(listOf('a', ' ', '\n', '/', '日')).bind())
            }
            checkAll(config(), fileNameArb, valueArb, valueArb, edit) { fileName, notice, command, (kind, at, char) ->
                val written = ProvisionalContent.of(fileName, command, notice, "a.b")
                assertTrue(ProvisionalContent.isStillProvisional(StringBuilder(written), written))
                val position = if (written.isEmpty()) 0 else at % (written.length + 1)
                val changed = when {
                    kind == 0 -> written.substring(0, position) + char + written.substring(position)
                    written.isEmpty() -> return@checkAll
                    kind == 1 -> written.removeRange(minOf(position, written.length - 1), minOf(position, written.length - 1) + 1)
                    else -> {
                        val p = minOf(position, written.length - 1)
                        if (written[p] == char) return@checkAll
                        written.substring(0, p) + char + written.substring(p + 1)
                    }
                }
                assertFalse("$fileName: $changed", ProvisionalContent.isStillProvisional(changed, written))
            }
        }
    }

    @Test
    fun `コマンドをPOSIXシェルの規則で分割するとtemplateArgsBuilderの引数と一致する`() {
        runBlocking {
            val rows = rowsOf("arch-a")
            val row = rows.row("data.Repository")
            val detail = row.template.detail ?: throw AssertionError()
            val module: KatachiModule = module()
            checkAll(config(), valueArb, valueArb, Arb.element(OnExistingChoice.entries)) { name, item, onExisting ->
                val args = templateArgsOf("data.Repository", detail, mapOf("name" to name, "item" to item), onExisting)
                val invocation: GradleTaskInvocation = templateInvocationOf(module, args)
                val command = generateCommandOf(invocation)
                val expected = listOf("./gradlew", invocation.taskPath) + args.flatMap { (k, v) -> listOf("--arg", "$k=$v") }
                assertEquals(command, expected, posixSplit(command))
            }
        }
    }

    @Test
    fun `空白改行BOMとpackageとコメントの組み合わせは空で識別子やimportが1つあれば中身あり`() {
        runBlocking {
            val fileFor = mapOf("//" to "A.kt", "#" to "a.properties", "<!--" to "a.xml")
            for ((marker, fileName) in fileFor) {
                val eol = Arb.element(listOf("\n", "\r\n", "\r"))
                checkAll(config(), piecesArb(marker), eol, Arb.element(listOf("", "\uFEFF"))) { pieces, lineBreak, bom ->
                    val text = bom + pieces.joinToString(lineBreak) { it.text }
                    val hasContent = pieces.any { it is Piece.Content }
                    // The oracle counts the first piece of a package line as empty only for the "//" table.
                    assertEquals("$fileName: ${text.replace("\r", "\\r").replace("\n", "\\n")}", !hasContent, EmptyFileRule.isEmpty(text, fileName))
                }
            }
        }
    }

    @Test
    fun `大きな入力でも最初の中身の行までしか読まない`() {
        runBlocking {
            val prefixes = listOf("", "package a.b\n", "// c\n\n", "/* a\n b */\n", "\uFEFF\n\n  \n")
            val contentLines = listOf("import x.Y", "class A {", "val v = 1", "package a; import c", "/* a */ fun f()", "x")
            checkAll(config(), Arb.list(Arb.element(prefixes), 0..4), Arb.element(contentLines), Arb.int(0..3)) { before, line, tailKind ->
                val head = before.joinToString("") + line
                val tail = "\n" + when (tailKind) {
                    0 -> "x".repeat(300_000)
                    1 -> "// c\n".repeat(50_000)
                    2 -> "/* never closed " + "*".repeat(200_000)
                    else -> " \n".repeat(100_000)
                }
                val chars = CountingChars(head + tail)
                assertFalse(EmptyFileRule.isEmpty(chars, "A.kt"))
                // Up to the end of the content line: its terminator may be looked at, nothing after it.
                assertTrue("read ${chars.maxIndex} of ${head.length}", chars.maxIndex <= head.length)
            }
        }
    }
}
