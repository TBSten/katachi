package me.tbsten.katachi.intellij.data.json

import me.tbsten.katachi.intellij.testing.DefinitionFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Definition JSON the parser refuses or reads around: versions, missing or mistyped keys, malformed text. */
class DefinitionJsonParserRejectionTest : DefinitionJsonParserTestBase() {
    @Test
    fun `知らないキーは無視され fileDeclarations が無い古い katachi の JSON は null として読む`() {
        val withExtra = text.replaceFirst("\"schemaVersion\": 1,", "\"schemaVersion\": 1,\n  \"future\": { \"x\": [1, 2] },")
        assertEquals(definition, parse(withExtra).definition)
        val explainedText = DefinitionFixtures.definitionText("synthetic-definition-explained")
        val oldKatachi = explainedText.replace("\"fileDeclarations\":", "\"fileDeclarationsRenamed\":")
        val roles = parse(oldKatachi).definition.roles
        assertTrue(roles.flatMap { it.constraints }.all { it.fileDeclarations == null })
        assertNull(roles.first().constraints.first().fileDeclarations)
    }

    @Test
    fun `schemaVersion が読める範囲に無ければ読まない`() {
        val failure = failureOf<KatachiUnsupportedDefinitionSchemaException>(text.replaceFirst("\"schemaVersion\": 1", "\"schemaVersion\": 2"))
        assertEquals(2, failure.found)
        assertEquals(listOf(1), failure.supported)
        assertTrue(failure.message.orEmpty(), "released together" in failure.message.orEmpty())
    }

    @Test
    fun `必須のキーが無いとどこかを示して読まない`() {
        val noKind = text.replaceFirst("\"kind\": \"Directory\"", "\"kindRenamed\": \"Directory\"")
        val failure = failureOf<KatachiIncompatibleDefinitionJsonException>(noKind)
        assertEquals("roles[0].layout[0].kind", failure.location)
        assertNull(failure.actual)
        val noSchema = failureOf<KatachiIncompatibleDefinitionJsonException>(text.replaceFirst("\"schemaVersion\": 1,", ""))
        assertEquals("schemaVersion", noSchema.location)
    }

    @Test
    fun `型が違うキーは期待と実際の型を示して読まない`() {
        val failure = failureOf<KatachiIncompatibleDefinitionJsonException>(text.replaceFirst("\"required\": false", "\"required\": \"no\""))
        assertEquals("roles[0].layout[0].required", failure.location)
        assertEquals("boolean", failure.expected)
        assertEquals("string", failure.actual)
        val badTime = failureOf<KatachiIncompatibleDefinitionJsonException>(text.replaceFirst("\"generatedAt\": \"2026-10-04T00:30:12Z\"", "\"generatedAt\": 20261004"))
        assertEquals("generatedAt", badTime.location)
        assertEquals("string (ISO-8601 instant)", badTime.expected)
    }

    @Test
    fun `templates の部分木の欠けは templates 配下の場所で報告される`() {
        val failure = failureOf<KatachiIncompatibleDefinitionJsonException>(text.replace("\"roleName\"", "\"roleNameRenamed\""))
        assertEquals("templates.templates[0].roleName", failure.location)
    }

    @Test
    fun `JSON でないものと空のファイルと途中で切れたものは Malformed`() {
        assertTrue(failureOf<KatachiMalformedDefinitionJsonException>("").problem.isNotEmpty())
        failureOf<KatachiMalformedDefinitionJsonException>("not json")
        failureOf<KatachiMalformedDefinitionJsonException>(text.take(text.length / 2))
    }

    @Test
    fun `配列や数値など object でない文書は Incompatible`() {
        failureOf<KatachiIncompatibleDefinitionJsonException>("[]")
    }

    @Test
    fun `例外の文面は英語で ASCII だけで直し方を言う`() {
        val message = failureOf<KatachiIncompatibleDefinitionJsonException>(text.replace("\"roleName\"", "\"x\"")).message.orEmpty()
        assertTrue(message, message.all { it.code < 0x80 })
        assertTrue(message, "released together" in message)
    }

    @Test
    fun `captures の wildcardIndex と transform は katachi が書けば読み 書かない古い JSON では 0 と null になる`() {
        // The hand-written fixture is from before the two keys.
        val old = future.roles.flatMap { it.layout }.flatMap { it.captures }
        assertTrue(old.isNotEmpty())
        assertTrue(old.all { it.wildcardIndex == 0 && it.transform == null })

        // The first capture katachi wrote, with both keys changed.
        val json = text.replaceFirst(""""wildcardIndex": 0""", """"wildcardIndex": 1""").replaceFirst(""""transform": null""", """"transform": "pascalCase"""")
        val changed = parse(json).definition.roles.flatMap { it.layout }.flatMap { it.captures }.first()
        assertEquals(1, changed.wildcardIndex)
        assertEquals("pascalCase", changed.transform)
    }
}
