package me.tbsten.katachi.script.internal

import java.nio.file.Path

private fun catalogAliasFor(root: Path, table: String, content: String) = catalogEntries(root, table).firstOrNull { it.content == content }?.alias

private fun catalogAliasEntry(root: Path, table: String, alias: String) = catalogEntries(root, table).firstOrNull { normAlias(it.alias) == normAlias(alias) }

private fun catalogAliasHasPrefixIn(root: Path, table: String, alias: String): Boolean {
    val a = normAlias(alias)
    return catalogEntries(root, table).any { val k = normAlias(it.alias); k != a && a.startsWith("$k.") }
}

private fun catalogAliasCamel(alias: String): String {
    val parts = alias.split(Regex("[-_.]"))
    return parts.first() + parts.drop(1).joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }
}

/** The Kotlin DSL accessor of [alias]; `.asProvider()` when another alias sits under it. The kit's `catalog_accessor_of_alias`. */
private fun catalogAccessorOfAlias(root: Path, table: String, alias: String): String {
    val a = normAlias(alias)
    val prefix = if (table == "plugins") "libs.plugins." else "libs."
    val grouped = catalogEntries(root, table).any { val k = normAlias(it.alias); k != a && k.startsWith("$a.") }
    return if (grouped) "$prefix$a.asProvider()" else "$prefix$a"
}

internal class CatalogPlan {
    val versions = mutableListOf<String>()
    val libraries = mutableListOf<String>()
    val plugins = mutableListOf<String>()

    /** Why the catalog cannot be used (ja to en); null when it can. */
    var fallback: Msg? = null

    /** The version entry the catalog already has for katachi when it is not the one asked for; null otherwise. */
    var keptVersion: KeptVersion? = null
    var plugin = ""
    var katachi = ""
    var konsist = ""
    var junitBom = ""
    var junitJupiter = ""
    var junitLauncher = ""
    var kotest = ""

    val added: Boolean get() = versions.isNotEmpty() || libraries.isNotEmpty() || plugins.isNotEmpty()

    /** `[table] line` for each addition, in the table order. The kit's `catalog_additions`. */
    fun additions(): List<String> = versions.map { "[versions] $it" } + libraries.map { "[libraries] $it" } + plugins.map { "[plugins] $it" }
}

private class CatalogConflict : RuntimeException()

/** Decides what to add to the catalog. The kit's `plan_catalog_entries`. */
internal fun planCatalogEntries(root: Path, version: String, konsist: Boolean, testFramework: String): CatalogPlan {
    val plan = CatalogPlan()

    fun planVersion(alias: String, value: String): String {
        val have = catalogAliasEntry(root, "versions", alias)
        if (have != null) {
            if (have.content == value) return have.alias
            plan.fallback = Messages.GradleFiles.aliasTakenVersion(alias, have.content)
            throw CatalogConflict()
        }
        plan.versions += "$alias = \"$value\""
        return alias
    }

    fun planItem(table: String, wanted: String, content: String, body: String): String {
        catalogAliasFor(root, table, content)?.let { return catalogAccessorOfAlias(root, table, it) }
        fun conflict(alias: String) {
            val other = catalogAliasEntry(root, table, alias)?.content ?: return
            if (other == content) return
            plan.fallback = Messages.GradleFiles.aliasTakenItem(alias, table, other)
            throw CatalogConflict()
        }
        conflict(wanted)
        var alias = wanted
        if (catalogAliasHasPrefixIn(root, table, alias)) {
            val camel = catalogAliasCamel(alias)
            if (camel != alias) {
                conflict(camel)
                alias = camel
            }
        }
        val line = "$alias = { $body }"
        if (table == "libraries") plan.libraries += line else plan.plugins += line
        return catalogAccessorOfAlias(root, table, alias)
    }

    try {
        var ref = catalogVersionRefForGroup(root, "me.tbsten.katachi").ifEmpty { catalogVersionRefFor(root, "plugins", KATACHI_PLUGIN_ID) }
        if (ref.isEmpty()) {
            ref = planVersion("katachi", version)
        } else {
            catalogAliasEntry(root, "versions", ref)?.content?.takeIf { it != version }?.let { plan.keptVersion = KeptVersion(ref, it) }
        }
        plan.plugin = planItem("plugins", "katachi", KATACHI_PLUGIN_ID, "id = \"$KATACHI_PLUGIN_ID\", version.ref = \"$ref\"")
        plan.katachi = planItem("libraries", "katachi", "me.tbsten.katachi:katachi", "module = \"me.tbsten.katachi:katachi\", version.ref = \"$ref\"")
        if (konsist) {
            plan.konsist = planItem("libraries", "katachiKonsist", "me.tbsten.katachi:katachi-konsist", "module = \"me.tbsten.katachi:katachi-konsist\", version.ref = \"$ref\"")
        }
        var junitRef = catalogVersionRefFor(root, "libraries", "org.junit:junit-bom").ifEmpty { catalogVersionRefFor(root, "libraries", "org.junit.jupiter:junit-jupiter") }
        if (junitRef.isEmpty()) junitRef = planVersion("junit", JUNIT_VERSION)
        plan.junitBom = planItem("libraries", "junit-bom", "org.junit:junit-bom", "module = \"org.junit:junit-bom\", version.ref = \"$junitRef\"")
        if (testFramework == "junit5") {
            plan.junitJupiter = planItem("libraries", "junit-jupiter", "org.junit.jupiter:junit-jupiter", "module = \"org.junit.jupiter:junit-jupiter\"")
        }
        plan.junitLauncher = planItem("libraries", "junit-platform-launcher", "org.junit.platform:junit-platform-launcher", "module = \"org.junit.platform:junit-platform-launcher\"")
        if (testFramework == "kotest") {
            var kotestRef = catalogVersionRefForGroup(root, "io.kotest")
            if (kotestRef.isEmpty()) kotestRef = planVersion("kotest", KOTEST_VERSION)
            plan.kotest = planItem("libraries", "kotest-runner-junit5", "io.kotest:kotest-runner-junit5", "module = \"io.kotest:kotest-runner-junit5\", version.ref = \"$kotestRef\"")
        }
    } catch (_: CatalogConflict) {
        // plan.fallback says why; scaffold writes literals instead.
    }
    return plan
}
