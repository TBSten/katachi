package me.tbsten.katachi.script.internal

import java.nio.file.Path

private val KATACHI_VERSION_FORMAT = Regex("^[0-9]+\\.[0-9]+\\.[0-9]+(-[0-9A-Za-z.]+)?$")
private val KOTLIN_VERSION_FORMAT = Regex("^[0-9]+\\.[0-9]+(\\.[0-9]+)?(-[0-9A-Za-z.]+)?$")

/** The katachi version `scaffold` writes, and where it came from. */
internal class KatachiVersionChoice(val version: String, val source: VersionSource)

/** The Kotlin version of the project, and whether it still needs `-Xcontext-parameters`. */
internal class KotlinChoice(val version: String, val contextFlag: Boolean)

/** The version: [explicit] (`--katachi`) > the one this command was released with > GitHub's latest. */
internal fun ScriptContext.resolveKatachiVersion(explicit: String): KatachiVersionChoice {
    var version = explicit
    var source = VersionSource.EXPLICIT
    if (version.isEmpty()) {
        cliKatachiVersion()?.let {
            version = it
            source = VersionSource.CLI
        }
    }
    if (version.isEmpty()) {
        version = fetchLatestVersion() ?: ""
        source = VersionSource.LATEST
    }
    if (version.isEmpty()) {
        die(Messages.Scaffold.cannotTellKatachiVersion)
    }
    if (!KATACHI_VERSION_FORMAT.matches(version)) dieUsage(Messages.Scaffold.couldNotReadKatachi(version))
    requireKatachiVersion(version, source)
    return KatachiVersionChoice(version, source)
}

/** [explicit] (`--kotlin`) or the version the project uses; dies when it is unreadable or older than katachi supports. */
internal fun ScriptContext.resolveKotlinVersion(root: Path, explicit: String?): KotlinChoice {
    var kotlin = explicit ?: ""
    var kotlinFile: String? = null
    if (kotlin.isEmpty()) {
        detectKotlinVersion(root)?.let {
            kotlin = it.version
            kotlinFile = it.file
        }
    }
    if (kotlin.isEmpty()) die(if (buildSrcUsesEmbeddedKotlin(root)) Messages.Scaffold.couldNotDetectEmbeddedKotlin else Messages.Scaffold.couldNotDetectKotlin)
    if (explicit != null && !KOTLIN_VERSION_FORMAT.matches(kotlin)) dieUsage(Messages.Scaffold.couldNotReadKotlin(kotlin))
    val (kotlinMajor, kotlinMinor) = majorMinor(kotlin) ?: dieUsage(Messages.Scaffold.couldNotReadKotlin(kotlin))
    if (kotlinMajor < KOTLIN_MIN_MAJOR || (kotlinMajor == KOTLIN_MIN_MAJOR && kotlinMinor < KOTLIN_MIN_MINOR)) {
        val message = kotlinTooOldMessage(root, kotlin, kotlinFile, forScaffold = true)
        die(Messages.Scaffold.afterUpgradingRunScaffold(message))
    }
    // Context parameters entered the language in 2.4; 2.2 / 2.3 need -Xcontext-parameters, and 2.4+ warns that it is redundant.
    return KotlinChoice(kotlin, contextFlag = kotlinMajor == 2 && kotlinMinor < 4)
}
