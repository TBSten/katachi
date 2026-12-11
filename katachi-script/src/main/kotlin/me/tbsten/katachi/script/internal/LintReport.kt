package me.tbsten.katachi.script.internal

import java.nio.file.Path

private val GRADLE_HOOKS = mapOf(
    "settings.gradle(.kts)" to "settingsScript { }",
    "build.gradle(.kts)" to "buildScript { }",
    "gradle.properties" to "gradleProperties { }",
    "gradlew" to "launcherScript { }",
    "gradle-wrapper.jar" to "wrapperJar { }",
    "gradle-wrapper.properties" to "wrapperProperties { }",
    "version catalog" to "versionCatalog { }",
)

/** The findings about what Roles hold: files of different kinds, Gradle files, constraints inside the Role. */
internal fun ScriptContext.printRoleFindings(f: LintFindings, roleCount: Int, uri: (Path) -> String) {
    if (f.warnings.isNotEmpty()) {
        say("")
        say(Messages.Lint.rolesSeemHoldFiles(f.warnings.size, roleCount))
        for ((r, reasons) in f.warnings) {
            say("")
            say("  ${uri(r.path)}:${r.line} Role \"${r.name}\"")
            for (x in reasons) say("    - $x")
        }
        say("")
        say(Messages.Lint.roleNameRoleStands)
    }
    if (f.gradleHand.isNotEmpty()) {
        val names = f.gradleHand.map { it.first.name }.toSortedSet().joinToString(", ")
        say("")
        say(Messages.Lint.gradleFilesDeclaredHand(names))
        say(Messages.Lint.gradleDeclaresWrapperSettings)
    }
    if (f.gradleConstrained.isNotEmpty()) {
        say("")
        say(Messages.Lint.gradleFilesInConstrainedRoles)
        for ((r, name, label) in f.gradleConstrained.sortedWith(compareBy({ it.first.path.toString() }, { it.first.line }))) {
            val hook = GRADLE_HOOKS[label] ?: "buildScript { }"
            say(Messages.LintNaming.gradleRoleHook(uri(r.path), r.line, r.name, name.substringAfterLast('/'), hook))
        }
        say(Messages.Lint.replacePlacementSingleLine)
    }
    if (f.inlineConstraintRoles.isNotEmpty()) {
        say("")
        say(Messages.LintNaming.inlineConstraintsInRoles(f.inlineConstraintRoles.size))
        for (r in f.inlineConstraintRoles) {
            val what = r.inlineConstraints.joinToString(", ") { pick(Messages.LintNaming.constraintAtLine(it.call, it.line)) }
            say(Messages.LintNaming.roleWhat(uri(r.path), r.line, r.name, what))
        }
        say(Messages.LintNaming.splitConstraintsIntoFunctions)
    }
}

/** The findings about how the definition is arranged: groups, names, files, documented = false. */
internal fun ScriptContext.printGroupAndNameFindings(f: LintFindings, uri: (Path) -> String) {
    if (f.flatGroups.isNotEmpty()) {
        say("")
        say(Messages.LintNaming.flatGroupsMoreRoles(f.flatGroups.size))
        for (g in f.flatGroups) say(Messages.LintNaming.groupRoles(uri(g.path), g.line, g.name, g.directRoles))
        say(Messages.LintNaming.nestGroupsOrderModule(FLAT_GROUP_ROLES))
    }
    if (f.sameWordGroups.isNotEmpty()) {
        say("")
        say(Messages.LintNaming.sameWordGroups(f.sameWordGroups.size, SAME_WORD_ROLES))
        for ((g, runs) in f.sameWordGroups) {
            say(Messages.LintNaming.groupRoles(uri(g.path), g.line, g.name, g.directRoles))
            for (run in runs) say(Messages.LintNaming.sharedWord(run.position, run.word, run.names.joinToString(", ")))
        }
        say(Messages.LintNaming.gatherSameWord)
    }
    if (f.lowercaseNames.isNotEmpty()) {
        say("")
        say(Messages.LintNaming.lowercaseNames(f.lowercaseNames.size))
        for ((kind, name, at) in f.lowercaseNames) {
            say(Messages.LintNaming.lowercaseName(uri(at.first), at.second, kind, name, name.replaceFirstChar { it.uppercaseChar() }))
        }
        say(Messages.LintNaming.nameInUpperCamelCase)
    }
    if (f.unsplitFiles.isNotEmpty()) {
        say("")
        say(Messages.LintNaming.filesNotSplitMore(f.unsplitFiles.size))
        for ((path, ds) in f.unsplitFiles) say("  ${uri(path)}: ${ds.joinToString(", ") { "${it.kind} \"${it.name}\"" }}")
        say(Messages.LintNaming.writeOneRolePer)
    }
    if (f.documentedCandidates.isNotEmpty()) {
        say("")
        say(Messages.LintNaming.candidatesDocumentedFalseReview(f.documentedCandidates.size))
        for ((r, what) in f.documentedCandidates) say(Messages.LintNaming.roleWhat(uri(r.path), r.line, r.name, what))
        say(Messages.LintNaming.setDocumentedFalseGenerated)
    }
}
