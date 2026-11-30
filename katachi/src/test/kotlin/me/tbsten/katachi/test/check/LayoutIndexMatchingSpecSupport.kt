package me.tbsten.katachi.test.check

import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.internal.LayoutIndex
import me.tbsten.katachi.dsl.ArchitectureScope
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.Glob
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.kotlin.ktFile

/**
 * Pins what `LayoutIndex` answers — which roles a file belongs to, which declarations claim
 * it and in what order, and which directories are known or ignored — against the plain
 * reading of the entries: every pattern tried against the path, in declaration order.
 *
 * The index is free to skip patterns that cannot match, but never to change an answer, so
 * every question is asked of both on the same paths and the two have to agree exactly.
 */
internal fun entriesOf(block: ArchitectureScope.() -> Unit): List<LayoutEntry> = architecture(block).flattenLayout()

/** The reading `LayoutIndex` has to agree with: every entry tried, in declaration order. */
internal class LinearReference(private val entries: List<LayoutEntry>) {
    private val files = entries.filter { it.kind == LayoutEntryKind.File }
    private val open = entries.filter { it.kind == LayoutEntryKind.AnyFile }
    private val ignored = entries.filter { it.kind == LayoutEntryKind.Ignore }.map { it.glob }
    private val known = entries.flatMapTo(linkedSetOf<String>()) { entry ->
        val segments = entry.path.split('/')
        val levels = if (entry.kind == LayoutEntryKind.File) segments.size - 1 else segments.size
        (1..levels).map { segments.take(it).joinToString("/") }
    }.map { Glob.compile(it) }

    fun rolesOf(file: String): List<Role> = matchesOn(file, files, open).keys.toList()

    fun claimsOn(file: String): List<LayoutEntry> =
        matchesOn(file, files.filterNot { it.synthetic }, open.filterNot { it.synthetic }).values.toList()

    fun isKnown(directory: String): Boolean = known.any { it.matches(directory) }

    fun isIgnored(directory: String): Boolean = ignored.any { it.matches(directory) }

    private fun matchesOn(file: String, fileEntries: List<LayoutEntry>, openEntries: List<LayoutEntry>): Map<Role, LayoutEntry> {
        val matched = LinkedHashMap<Role, LayoutEntry>()
        for (entry in fileEntries) if (entry.glob.matches(file)) matched.putIfAbsent(entry.role, entry)
        val directory = file.substringBeforeLast('/', missingDelimiterValue = "")
        if (directory.isNotEmpty()) {
            for (entry in openEntries) if (entry.glob.matches(directory)) matched.putIfAbsent(entry.role, entry)
        }
        return matched
    }
}

/** A definition mixing literal paths, `*`, `**`, escapes, module keys and overlaps. */
internal val mixedDefinition: ArchitectureScope.() -> Unit = {
    "ui".group {
        "Screen".role {
            layout {
                "home" { "*Screen".ktFile(); "HomeScreen".ktFile() }
                "feature" / "*" / "ui" / "*".ktFile()
            }
        }
        "ViewModel".role {
            layout {
                "home" { "*ViewModel".ktFile(); "*".ktFile() }
                "feature" / "**" / "*ViewModel".ktFile()
            }
        }
        "Open".role {
            layout {
                "home" { anyFile() }
                "generated" / "**" { anyFile() }
                "**" / "assets" { anyFile() }
            }
        }
    }
    "build".group {
        "Gradle".role {
            layout {
                "build.gradle.kts".file()
                "settings.gradle.kts".file()
                "**" / "build.gradle.kts".file()
                "gradle" / "libs.versions.toml".file()
                "build".ignore()
                "**" / "build".ignore()
                "tmp" / "*".ignore()
            }
        }
        "Literal".role {
            layout {
                "weird" / "a\\*b.kt".file()
                "weird" / "x\\*y" { "*.kt".file() }
                "docs" / "**".file()
            }
        }
    }
    "modules".group {
        "Feature".role { layout { "feature/*" { "src" / "main" / "kotlin" / "**" / "*.kt".file() } } }
        "App".role { layout { "app" { "src" { anyFile() } } } }
    }
}

internal val handPickedPaths = listOf(
    "build.gradle.kts", "settings.gradle.kts", "README.md",
    "home/HomeScreen.kt", "home/HomeViewModel.kt", "home/Other.kt", "home/README.md", "home",
    "feature/profile/ui/ProfileScreen.kt", "feature/profile/ProfileViewModel.kt", "feature/ProfileViewModel.kt",
    "feature/profile/deep/er/ProfileViewModel.kt", "feature/profile/build.gradle.kts",
    "feature/profile/src/main/kotlin/Foo.kt", "feature/profile/src/main/kotlin/a/b/Foo.kt",
    "feature/profile/src", "feature/profile/src/main",
    "generated/Out.kt", "generated/x/y/Out.kt", "generated",
    "assets/logo.png", "app/src/assets/logo.png", "a/b/c/assets/logo.png",
    "app/build.gradle.kts", "app/src/Foo.kt", "app/src/main/Foo.kt", "app/build", "app/build/x.txt",
    "build", "build/out.txt", "x/y/build", "tmp/cache", "tmp", "tmp/cache/deeper",
    "weird/a*b.kt", "weird/aXb.kt", "weird/a\\*b.kt", "weird/x*y/Foo.kt", "weird/xZy/Foo.kt", "weird/x*y",
    "docs", "docs/index.md", "docs/a/b/c.md", "gradle/libs.versions.toml",
)

private fun directoriesOf(paths: List<String>): Set<String> = paths.flatMapTo(linkedSetOf()) { path ->
    val segments = path.split('/')
    (1..segments.size).map { segments.take(it).joinToString("/") }
}

internal fun LayoutIndex.shouldAgreeWith(reference: LinearReference, paths: List<String>) {
    for (path in paths) {
        withClue(path) {
            rolesOf(path) shouldBe reference.rolesOf(path)
            claimsOn(path).map { it.identity() } shouldBe reference.claimsOn(path).map { it.identity() }
        }
    }
    for (directory in directoriesOf(paths)) {
        withClue(directory) {
            isKnown(directory) shouldBe reference.isKnown(directory)
            isIgnored(directory) shouldBe reference.isIgnored(directory)
        }
    }
}

private fun LayoutEntry.identity(): Int = System.identityHashCode(this)
