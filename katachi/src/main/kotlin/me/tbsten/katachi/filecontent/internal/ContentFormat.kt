package me.tbsten.katachi.filecontent.internal

import me.tbsten.katachi.InternalKatachiApi

/**
 * Which files a format's block reads, and what the report calls them.
 *
 * A block reads the files of its role whose name ends in one of [extensions] and skips the rest,
 * the way `ktFileContent { }` reads `.kt` files.
 *
 * ## Example 1: a format with one extension
 * ```kt
 * private val JSON = ContentFormat(name = "JSON", extensions = listOf(".json"))
 * ```
 *
 * ## Example 2: a spelling that skips files another spelling reads
 * ```kt
 * ContentFormat(
 *     name = "YAML",
 *     extensions = listOf(".yaml"),
 *     alternatives = listOf("ymlFileContent { }", "yamlFileContent(includeYml = true) { }"),
 * )
 * ```
 *
 * @property name what the report calls the format, such as `JSON`.
 * @property extensions the endings of the file names the block reads, each with its dot: `.json`.
 * @property alternatives the spellings that read the files this one skips, for the error of a block
 *   that reads none of its files to suggest.
 */
@InternalKatachiApi
public class ContentFormat(
    public val name: String,
    public val extensions: List<String>,
    public val alternatives: List<String> = emptyList(),
)
