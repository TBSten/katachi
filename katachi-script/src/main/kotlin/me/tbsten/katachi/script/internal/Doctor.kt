package me.tbsten.katachi.script.internal

import kotlin.io.path.isRegularFile

/** Commands git would rather have; without them some checks are skipped. The kit's `REC_ALL`. */
internal fun ScriptContext.warnMissingGit() {
    if (findOnPath("git") != null) return
    err(
        "\n[!] " + pick(Messages.Doctor.theseCommandsNotFound) + "\n" +
            "    - git: " + pick(Messages.Doctor.xcodeSelectInstallBrew) + "\n" +
            "      " + pick(Messages.Doctor.withoutGitCommandCannot),
    )
}

/** `doctor`: what this command needs, Gradle's JDK and the project's Kotlin. The kit's `cmd_doctor`. */
internal fun ScriptContext.runDoctor(args: List<String>): Int {
    val parsed = parseArgs(commandSpec("doctor"), args)
    parsed.positionals.firstOrNull()?.let { dieUsage(Messages.Doctor.doctorUnknownOption(it)) }
    parsed.value("--lang")?.let(::setLangOption)
    warnMissingGit()
    val kotlin = detectKotlinVersion(cwd)
    val kotlinIsTooOld = kotlin != null && kotlinTooOld(kotlin.version)
    // The first line is the verdict: it must not say "everything is available" above a warning.
    val jdk = detectGradleJdk(cwd)
    if (kotlinIsTooOld || jdk.needsAttention) {
        say(Messages.Doctor.somethingNeedsAttention(ScriptVersion.current()))
    } else {
        say(Messages.Doctor.everythingNeedsAvailableKatachi(ScriptVersion.current()))
    }
    checkGradleJdk(cwd, jdk)
    if (kotlin != null) {
        note(Messages.Doctor.kotlin(kotlin.version, fileUri(kotlin.file), kotlinIsTooOld))
        if (kotlinIsTooOld) warn(kotlinTooOldMessage(cwd, kotlin.version, kotlin.file, forScaffold = false))
    } else if (listOf("settings.gradle.kts", "settings.gradle").none { cwd.resolve(it).isRegularFile() }) {
        // Not at the root of a Gradle project: Kotlin was not looked at, which is not "all is well".
        note(Messages.Doctor.noGradleProjectHere)
    }
    when (val lookup = lookupWorkdir()) {
        is WorkdirLookup.Ambiguous -> warn(ambiguousWorkdirMessage(lookup))
        is WorkdirLookup.Misconfigured -> warn(misconfiguredWorkdirMessage(lookup))
        else -> Unit
    }
    // The same state scaffold stops on, so a CI that reads only the exit code sees it too.
    return if (kotlinIsTooOld) 1 else 0
}

/** `--lang` of doctor. The kit's `set_lang_option`. */
internal fun ScriptContext.setLangOption(value: String) {
    lang = Lang.of(value) ?: dieUsage(Messages.Doctor.langMustEnJa(value))
}
