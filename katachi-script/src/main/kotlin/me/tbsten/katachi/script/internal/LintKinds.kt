package me.tbsten.katachi.script.internal

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isRegularFile

/** The kinds of files `lint` tells apart, and the builds gradle() does not cover. */
internal class LintKinds(
    /** (pattern on the lower-cased file name, label, whether gradle() declares it). */
    private val table: List<Triple<Regex, String, Boolean>>,
    /** buildSrc and the builds settings includes. */
    private val includedBuilds: Set<String>,
) {
    fun inIncludedBuild(where: String): Boolean {
        val w = where.replace('\\', '/').replace(':', '/').trimStart('/')
        return includedBuilds.any { w == it || w.startsWith("$it/") }
    }

    /** The label of [name]'s kind (null when it is none of them), and whether gradle() declares it. */
    fun kindOf(name: String): Pair<String?, Boolean> {
        val base = name.substringAfterLast('/').lowercase()
        return table.firstOrNull { it.first.containsMatchIn(base) }?.let { it.second to it.third } ?: (null to false)
    }
}

internal fun ScriptContext.lintKinds(projectRoot: Path): LintKinds {
    val included = lintIncludedBuilds(projectRoot)
    return LintKinds(lintKindTable(), included)
}

private fun ScriptContext.lintKindTable(): List<Triple<Regex, String, Boolean>> = listOf(
    Triple("^settings\\.gradle(\\.kts)?$", "settings.gradle(.kts)", true),
    Triple("^build\\.gradle(\\.kts)?$", "build.gradle(.kts)", true),
    Triple("^gradle\\.properties$", "gradle.properties", true),
    Triple("^gradlew(\\.bat)?$", "gradlew", true),
    Triple("^gradle-wrapper\\.jar$", "gradle-wrapper.jar", true),
    Triple("^gradle-wrapper\\.properties$", "gradle-wrapper.properties", true),
    Triple("\\.versions\\.toml$", "version catalog", true),
    Triple("^local\\.properties$", "local.properties", false),
    Triple("^readme", "README", false),
    Triple("^(licen[cs]e|copying|notice)", "LICENSE", false),
    Triple("^contributing", "CONTRIBUTING", false),
    Triple("^(changelog|changes|release[-_]?notes)", "CHANGELOG", false),
    Triple("^code[-_]of[-_]conduct", "CODE_OF_CONDUCT", false),
    Triple("^security\\.md$", "SECURITY.md", false),
    Triple("^(claude|agents|gemini|copilot-instructions)\\.md$", pick(Messages.Lint.aiAgentInstructions), false),
    Triple("^\\.gitignore$", ".gitignore", false),
    Triple("^\\.gitattributes$", ".gitattributes", false),
    Triple("^\\.editorconfig$", ".editorconfig", false),
    Triple("^androidmanifest\\.xml$", "AndroidManifest.xml", false),
    Triple("^proguard-rules\\.pro$", "proguard-rules.pro", false),
    Triple("^renovate\\.json5?$", "renovate", false),
    Triple("^gemfile(\\.lock)?$", "Gemfile", false),
    Triple("^dangerfile", "Dangerfile", false),
    Triple("^(package(-lock)?\\.json|yarn\\.lock|pnpm-lock\\.yaml)$", "npm", false),
    Triple("^(detekt|lint)[^/]*\\.(yml|yaml|xml)$", pick(Messages.Lint.staticAnalysisConfig), false),
).map { (pattern, label, gradle) -> Triple(Regex(pattern), label, gradle) }

/** buildSrc and the builds settings includes: gradle() does not cover them. */
private fun lintIncludedBuilds(projectRoot: Path): Set<String> {
    val found = linkedSetOf("buildSrc")
    for (name in listOf("settings.gradle.kts", "settings.gradle")) {
        val file = projectRoot.resolve(name)
        if (!file.isRegularFile()) continue
        val src = String(Files.readAllBytes(file), Charsets.UTF_8)
        for (m in Regex("\\bincludeBuild\\s*\\(?\\s*[\"']([^\"']+)[\"']").findAll(src)) {
            val d = Path.of(m.groupValues[1]).normalize().toString().replace('\\', '/').ifEmpty { "." }
            if (d != "." && !d.startsWith("..")) found += d
        }
    }
    return found
}
