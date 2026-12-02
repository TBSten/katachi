package me.tbsten.katachi.script.internal

import java.nio.file.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * The directories of other builds under [root]: a settings file of their own, and the root's settings neither includes them
 * as a project nor pulls them in with includeBuild (a docs snippet or a sample that builds alone). buildSrc belongs to the
 * build even with a settings file.
 */
internal class OtherBuilds(root: Path) {
    private val root: Path = root.normalize()

    private val members: Set<Path> = (listOf("buildSrc") + includedBuildDirs(root) + includedProjectDirs(root))
        .map { this.root.resolve(it).normalize() }
        .toSet()

    operator fun contains(dir: Path): Boolean {
        val normalized = dir.normalize()
        if (normalized == root || normalized in members) return false
        return normalized.resolve("settings.gradle.kts").isRegularFile() || normalized.resolve("settings.gradle").isRegularFile()
    }
}

// ---------------------------------------------------------------- plugins { } and buildscript { }

private val BLOCK_START = Regex("^\\s*(plugins|buildscript)\\s*\\{")

/**
 * The lines inside the top-level plugins { } and buildscript { } of [file], line comments removed
 * (only a `//` not after `:`, so `https://` survives). Braces in strings do not count. The kit's
 * `root_plugin_blocks`.
 */
internal fun rootPluginBlocks(file: Path): List<String> {
    val out = mutableListOf<String>()
    var inBlock = false
    var depth = 0
    for (line in file.linesOrEmpty().map(::stripLineComment)) {
        if (!inBlock && depth == 0 && BLOCK_START.containsMatchIn(line)) inBlock = true
        if (inBlock) out += line
        val bare = line.replace(Regex("/\\*[^*]*\\*/"), "")
            .replace(Regex("\"([^\"\\\\]|\\\\.)*\""), "")
            .replace(Regex("'([^'\\\\]|\\\\.)'"), "")
        depth += bare.count { it == '{' } - bare.count { it == '}' }
        if (depth < 0) depth = 0
        if (inBlock && depth == 0) inBlock = false
    }
    return out
}

// ---------------------------------------------------------------- the version catalog

/** One `alias = ...` of a catalog table: the alias as written, its content (group:name, id or value) and version.ref. */
internal class CatalogEntry(val alias: String, val content: String, val versionRef: String)

private fun catalogField(value: String, name: String): String {
    val match = Regex("(^|[{,\\s])$name\\s*=\\s*[\"'][^\"']*[\"']").find(value) ?: return ""
    return unquote(match.value.replaceFirst(Regex("^[^=]*=\\s*"), ""))
}

/** The one-line entries of `[table]` in gradle/libs.versions.toml. The kit's `catalog_entries`. */
internal fun catalogEntries(root: Path, table: String): List<CatalogEntry> {
    val result = mutableListOf<CatalogEntry>()
    var section = ""
    for (raw in root.resolve(CATALOG_FILE).linesOrEmpty()) {
        val line = raw.substringBefore('#')
        if (Regex("^\\s*\\[").containsMatchIn(line)) {
            section = line.replace(Regex("[\\[\\]\\s]"), "")
            continue
        }
        if (section != table || !line.contains('=')) continue
        val key = line.replace(Regex("\\s*=.*"), "").replace(Regex("[\\s\"']"), "")
        val value = line.replaceFirst(Regex("^[^=]*=\\s*"), "")
        var content = ""
        var ref = ""
        if (value.startsWith("\"") || value.startsWith("'")) {
            val v = unquote(value)
            content = if (table == "versions") {
                v
            } else {
                val parts = v.split(":")
                if (table == "libraries" && parts.size >= 2) "${parts[0]}:${parts[1]}" else parts[0]
            }
        } else if (table == "libraries") {
            content = catalogField(value, "module")
            if (content.isEmpty()) {
                val group = catalogField(value, "group")
                val name = catalogField(value, "name")
                if (group.isNotEmpty() && name.isNotEmpty()) content = "$group:$name"
            }
            ref = catalogField(value, "version.ref")
        } else if (table == "plugins") {
            content = catalogField(value, "id")
            ref = catalogField(value, "version.ref")
        }
        if (key.isNotEmpty() && content.isNotEmpty()) result += CatalogEntry(key, content, ref)
    }
    return result
}

/**
 * The accessors (as regex) of the catalog aliases that point at the Kotlin Gradle plugin: the
 * `[plugins]` ones for org.jetbrains.kotlin.<id> and the `[libraries]` ones for kotlin-gradle-plugin,
 * judged by content since an alias can be anything. The kit's `catalog_kotlin_accessors`.
 */
internal fun catalogKotlinAccessors(root: Path, kind: String): List<String> {
    val result = mutableListOf<String>()
    var section = ""
    val pluginHit = Regex("[\"']org\\.jetbrains\\.kotlin\\.($KOTLIN_KGP_IDS)([\"':]|$)")
    for (raw in root.resolve(CATALOG_FILE).linesOrEmpty()) {
        val line = raw.substringBefore('#')
        if (Regex("^\\s*\\[").containsMatchIn(line)) {
            section = line
            continue
        }
        val hit = (kind == "plugins" && Regex("^\\s*\\[plugins]").containsMatchIn(section) && pluginHit.containsMatchIn(line)) ||
            (
                kind == "libraries" && Regex("^\\s*\\[libraries]").containsMatchIn(section) &&
                    (
                        line.contains("org.jetbrains.kotlin:kotlin-gradle-plugin") ||
                            (Regex("org\\.jetbrains\\.kotlin[\"']").containsMatchIn(line) && Regex("name\\s*=\\s*[\"']kotlin-gradle-plugin[\"']").containsMatchIn(line))
                        )
                )
        if (!hit) continue
        val key = line.trimStart().replace(Regex("\\s*=.*"), "").replace(Regex("[\"']"), "").replace(Regex("[-_.]"), "\\\\.")
        result += if (kind == "plugins") "libs\\.plugins\\.$key([^A-Za-z0-9_.]|$)" else "libs\\.$key([^A-Za-z0-9_.]|$)"
    }
    return result
}

/** [catalogKotlinAccessors] of every kind in [kinds] joined with `|`; "" when none. */
internal fun catalogKotlinAccessorsJoined(root: Path, vararg kinds: String): String = kinds.flatMap { catalogKotlinAccessors(root, it) }.joinToString("|")

internal fun catalogVersionRefFor(root: Path, table: String, content: String): String = catalogEntries(root, table).firstOrNull { it.content == content }?.versionRef ?: ""

/** The first version.ref of a `[libraries]` entry in [group]. The kit's `catalog_version_ref_for_group`. */
internal fun catalogVersionRefForGroup(root: Path, group: String): String =
    catalogEntries(root, "libraries").firstOrNull { it.content.startsWith("$group:") && it.versionRef.isNotEmpty() }?.versionRef ?: ""

/** Whether settings maps `libs` to something other than gradle/libs.versions.toml. The kit's `catalog_is_remapped`. */
internal fun catalogIsRemapped(root: Path, settings: GradleFile): Boolean {
    val text = root.resolve(settings.name).linesOrEmpty().naiveStripped().joinToString("\n")
    if (!Regex("versionCatalogs\\s*\\{").containsMatchIn(text)) return false
    return !Regex("[\"'](\\./)?gradle/libs\\.versions\\.toml[\"']").containsMatchIn(text)
}

/** What scaffold adds to the catalog and the accessors build.gradle.kts uses. The kit's `SC_CAT_*` / `SC_ACC_*`. */
internal class KeptVersion(val alias: String, val existing: String)

private fun Path.linesOrEmpty(): List<String> = if (isRegularFile()) runCatching { editLines() }.getOrDefault(emptyList()) else emptyList()
