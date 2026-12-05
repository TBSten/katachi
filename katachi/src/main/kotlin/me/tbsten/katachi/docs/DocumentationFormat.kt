package me.tbsten.katachi.docs

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi

/**
 * What [GenerateDocumentation] writes the role reference as.
 *
 * Every format is built from the same declarations, so the three never disagree about what the
 * rules are. A [DocumentationMode.Check] compares in the format chosen here.
 *
 * ## Example 1: pick the format from the command line
 * ```kt
 * import me.tbsten.katachi.docs.DocumentationFormat
 * import me.tbsten.katachi.docs.GenerateDocumentation
 *
 * // ./gradlew katachiDocs --arg format=html
 * GenerateDocumentation.Args(format = DocumentationFormat.Html)
 * ```
 *
 * ## Example 2: write one JSON file for a tool to read
 * ```kt
 * import me.tbsten.katachi.docs.DocumentationFormat
 * import me.tbsten.katachi.docs.GenerateDocumentation
 *
 * // ./gradlew katachiDocs --arg format=json
 * GenerateDocumentation.Args(format = DocumentationFormat.Json)
 * ```
 */
@ExperimentalKatachiApi
@Serializable
public enum class DocumentationFormat {
    /** One `.md` page per role and group, linked to one another. The default. */
    @SerialName("markdown")
    Markdown,

    /**
     * The same pages as [Markdown], as `.html` files with the same names, linked to one another.
     *
     * Each page stands alone (no script, no external file) and holds no markup other than what
     * the definition's own words produce: a description cannot put HTML into the page.
     */
    @SerialName("html")
    Html,

    /**
     * The whole reference in one `architecture.json`: the groups, the roles with their
     * placements, constraints and examples.
     *
     * The file always carries `schemaVersion`; a key is only added without bumping it, and
     * renaming or removing one bumps it. Until 1.0 the shape may still change without notice.
     * What a constraint adds to a role's page as free text (its custom sections) is not in it.
     *
     * ## Example: read the roles of a definition
     * ```json
     * {
     *   "schemaVersion": 1,
     *   "title": "My project",
     *   "roles": [
     *     { "name": "Screen", "group": "ui", "placements": [] }
     *   ]
     * }
     * ```
     */
    @SerialName("json")
    Json,
}
