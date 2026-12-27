package me.tbsten.katachi.script.internal

import java.nio.file.Path
import kotlin.io.path.isRegularFile

/** A value with where it came from, in both languages. */
internal class Sourced(val value: String, val source: Msg)

/** The spec style of plain `--test-framework kotest` (KATACHI-301). */
internal const val DEFAULT_KOTEST_STYLE: String = "fun"

/** The test framework as asked for ([requested]), split into the framework and the Kotest spec style. */
internal class TestFrameworkChoice(val requested: Sourced) {
    /** `junit5` or `kotest`: `kotest-free` is kotest with the test written as a FreeSpec (KATACHI-301). */
    val name: String = if (requested.value.startsWith("kotest")) "kotest" else requested.value

    /** The Kotest spec style; plain `kotest` is a FunSpec. */
    val kotestStyle: String =
        if (name == "kotest") requested.value.removePrefix("kotest").removePrefix("-").ifEmpty { DEFAULT_KOTEST_STYLE } else DEFAULT_KOTEST_STYLE
}

/** How dependencies are written, why the catalog was not used ([note]), and what the catalog gets ([plan]). */
internal class DependencyChoice(val style: Sourced, val note: Msg?, val plan: CatalogPlan) {
    val catalog: Boolean get() = style.value == "catalog"
}

/**
 * The test framework: [arg] (`--test-framework`) > preferences.testFramework > detected > junit5.
 * An unknown preference is a usage error, like an unknown --test-framework.
 */
internal fun ScriptContext.resolveTestFramework(root: Path, moduleDir: String, arg: String?): TestFrameworkChoice {
    val (detected, detectedFrom) = detectTestFramework(root, moduleDir)
    val pref = if (arg == null) preference("testFramework") else ""
    val requested = when {
        arg != null -> Sourced(arg, Msg("--test-framework", "--test-framework"))
        pref in TEST_FRAMEWORKS -> Sourced(pref, Msg("preferences.testFramework", "preferences.testFramework"))
        pref.isNotEmpty() -> dieUsage(Messages.Scaffold.unknownValuePreferencesTestframework(pref))
        detectedFrom != null -> Sourced(detected, Messages.Scaffold.detected(detectedFrom))
        else -> Sourced(detected, Messages.Scaffold.defaultNoKotestDependency)
    }
    return TestFrameworkChoice(requested)
}

/**
 * How dependencies are written: [arg] (`--deps`) > preferences.dependencyStyle > catalog when there is one > literal.
 * Falls back to literal when the catalog cannot take the entries, unless `--deps catalog` asked for it.
 */
internal fun ScriptContext.resolveDependencyStyle(
    root: Path,
    settings: GradleFile,
    arg: String?,
    version: String,
    konsist: Boolean,
    testFramework: String,
): DependencyChoice {
    val pref = if (arg == null) preference("dependencyStyle") else ""
    val asked = when {
        arg != null -> Sourced(arg, Msg("--deps", "--deps"))
        pref == "catalog" || pref == "literal" -> Sourced(pref, Msg("preferences.dependencyStyle", "preferences.dependencyStyle"))
        pref.isNotEmpty() -> dieUsage(Messages.Scaffold.unknownValuePreferencesDependencystyle(pref))
        root.resolve(CATALOG_FILE).isRegularFile() -> Sourced("catalog", Messages.Scaffold.detectedCatalog)
        else -> Sourced("literal", Messages.Scaffold.noCatalogFile)
    }
    if (asked.value != "catalog") return DependencyChoice(asked, null, CatalogPlan())
    var plan = CatalogPlan()
    val note = when {
        !root.resolve(CATALOG_FILE).isRegularFile() -> Messages.Scaffold.noCatalogFile
        catalogIsRemapped(root, settings) -> Messages.ScaffoldGradleEdits.catalogRemapped(fileUri(settings.name))
        else -> {
            plan = planCatalogEntries(root, version, konsist, testFramework)
            plan.fallback
        }
    } ?: return DependencyChoice(asked, null, plan)
    if (arg != null) dieUsage(Messages.Scaffold.useDepsLiteralFix(note))
    return DependencyChoice(Sourced("literal", Messages.Scaffold.notWrittenCatalog(asked.source)), note, plan)
}

/** The Kotlin plugin line of the module: with the catalog's Kotlin JVM alias when [placement] puts it in the module and there is one. */
internal fun kotlinPluginLine(root: Path, placement: KotlinPlacement, kotlin: String, catalog: Boolean): String {
    if (placement != KotlinPlacement.MODULE) return "kotlin(\"jvm\")"
    val literal = "kotlin(\"jvm\") version \"$kotlin\""
    if (!catalog) return literal
    val entry = catalogEntries(root, "plugins").firstOrNull { it.content == "org.jetbrains.kotlin.jvm" } ?: return literal
    val norm = entry.alias.replace('_', '.').replace('-', '.')
    val grouped = catalogEntries(root, "plugins").any { other -> val k = other.alias.replace('_', '.').replace('-', '.'); k != norm && k.startsWith("$norm.") }
    return "alias(libs.plugins.$norm${if (grouped) ".asProvider()" else ""})"
}
