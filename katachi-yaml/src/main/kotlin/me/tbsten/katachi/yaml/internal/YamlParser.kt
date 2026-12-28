@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.yaml.internal

import it.krzeminski.snakeyaml.engine.kmp.api.LoadSettings
import it.krzeminski.snakeyaml.engine.kmp.api.lowlevel.Compose
import it.krzeminski.snakeyaml.engine.kmp.exceptions.Mark
import it.krzeminski.snakeyaml.engine.kmp.exceptions.MarkedYamlEngineException
import it.krzeminski.snakeyaml.engine.kmp.exceptions.YamlEngineException
import it.krzeminski.snakeyaml.engine.kmp.nodes.MappingNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Node
import it.krzeminski.snakeyaml.engine.kmp.nodes.ScalarNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.SequenceNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Tag
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentArray
import me.tbsten.katachi.filecontent.internal.ContentLocation
import me.tbsten.katachi.filecontent.internal.ContentMember
import me.tbsten.katachi.filecontent.internal.ContentNode
import me.tbsten.katachi.filecontent.internal.ContentObject
import me.tbsten.katachi.filecontent.internal.ContentParseResult
import me.tbsten.katachi.filecontent.internal.ContentScalar
import me.tbsten.katachi.filecontent.internal.ContentScalarKind

/**
 * Reads [text] as one YAML 1.2 document into a [ContentNode] tree that remembers where every
 * value and key started.
 *
 * - A scalar is a number, boolean or null when YAML reads it as one (`80`, `true`, `null`, `~`),
 *   and a string otherwise, including everything in quotes.
 * - An alias stands for a copy of what its anchor names, and a `<<` merge key is merged in, so a
 *   file is checked as the tool reading it sees it. More aliases than 50 are refused.
 * - A key written twice is kept twice, so the check can report it.
 * - An empty file is a single null; a file of several documents (`---` between them) is reported as not
 *   supported, since it is valid YAML and not a syntax error.
 *
 * ## Example 1: a parsed object
 * ```kt
 * val result = parseYaml("name: app")
 * ```
 */
@InternalKatachiApi
public fun parseYaml(text: String): ContentParseResult = try {
    val node = Compose(SETTINGS).compose(text)
    ContentParseResult.Parsed(node?.let { it.toContent(emptyList()) } ?: ContentScalar(ContentLocation(1, 1), ContentScalarKind.Null, "null"))
} catch (e: MarkedYamlEngineException) {
    if (e.problem?.contains("expected a single document") == true) {
        // Valid YAML (a Kubernetes manifest, a `---` separated file), so it is not a syntax error to fix.
        ContentParseResult.Invalid(
            message = "The file holds several YAML documents (separated by `---`). It is valid YAML, but katachi reads one document per file.",
            location = null,
            howToFix = "Put each document in a file of its own, or leave this file to a `fileConstraint { }` that reads it itself",
            label = "Not supported",
        )
    } else {
        ContentParseResult.Invalid(e.problem ?: e.message.orEmpty(), (e.problemMark ?: e.contextMark)?.toLocation())
    }
} catch (e: YamlEngineException) {
    ContentParseResult.Invalid(e.message.orEmpty(), null)
} catch (e: RecursiveAliasError) {
    ContentParseResult.Invalid("An alias refers to a node it is inside of", e.location)
}

private val SETTINGS = LoadSettings(allowDuplicateKeys = true, maxAliasesForCollections = MAX_ALIASES)

private const val MAX_ALIASES = 50

private const val MAX_DEPTH = 512

private class RecursiveAliasError(val location: ContentLocation) : RuntimeException()

private fun Mark.toLocation(): ContentLocation = ContentLocation(line + 1, column + 1)

private fun Node.location(): ContentLocation = startMark?.toLocation() ?: ContentLocation(1, 1)

/** [path] holds the collections being read, so an alias that points at one of them is caught. */
private fun Node.toContent(path: List<Node>): ContentNode {
    if (path.any { it === this }) throw RecursiveAliasError(location())
    if (path.size > MAX_DEPTH) throw YamlEngineException("Nesting deeper than $MAX_DEPTH levels")
    return when (this) {
        is MappingNode -> ContentObject(
            location(),
            value.map { ContentMember(it.keyNode.keyText(), it.keyNode.location(), it.valueNode.toContent(path + this)) },
        )
        is SequenceNode -> ContentArray(location(), value.map { it.toContent(path + this) })
        is ScalarNode -> ContentScalar(location(), kindOf(tag), value)
        else -> ContentScalar(location(), ContentScalarKind.Null, "null")
    }
}

private fun Node.keyText(): String = if (this is ScalarNode) value else "[complex key]"

private fun kindOf(tag: Tag): ContentScalarKind = when (tag) {
    Tag.INT, Tag.FLOAT -> ContentScalarKind.Number
    Tag.BOOL -> ContentScalarKind.Boolean
    Tag.NULL -> ContentScalarKind.Null
    else -> ContentScalarKind.String
}
