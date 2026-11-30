package me.tbsten.katachi.intellij.data.json

import me.tbsten.katachi.intellij.testing.DefinitionFixtures

abstract class DefinitionJsonParserTestBase {
    internal val name = "synthetic-definition-structure"

    internal val text = DefinitionFixtures.definitionText(name)

    internal val parsed = DefinitionFixtures.parsed(name)

    internal val definition = parsed.definition

    internal val basic = DefinitionFixtures.definition("synthetic-definition-basic")

    internal val explained = DefinitionFixtures.definition("synthetic-definition-explained")

    internal val future = DefinitionFixtures.definition("handwritten-definition-future")

    internal val moduleCapture = DefinitionFixtures.definition("handwritten-module-capture-definition")

    internal fun parse(json: String) = parseDefinitionJson(json, DefinitionFixtures.path(name))

    internal inline fun <reified T : Throwable> failureOf(json: String): T =
        runCatching { parse(json) }.exceptionOrNull() as? T ?: throw AssertionError("expected ${T::class.simpleName}")
}
