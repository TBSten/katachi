package me.tbsten.katachi.script.internal

import java.nio.file.Path

// `lint`: lists the Roles that seem to hold files of different kinds, and the other checks of the
// guide's step 3 (flat groups, files not split, documented = false candidates). Reads the definition
// as Gradle evaluated it (DefinitionModel), never the source text. Findings never fail it, except one:
// the four roles of katachiDefinition borrowed one by one (KATACHI-491), which exits 1.

/** `lint`. */
internal fun ScriptContext.runLint(args: List<String>): Int {
    val parsed = parseArgs(commandSpec("lint"), args)
    parsed.positionals.firstOrNull()?.let { dieUsage(Messages.Lint.unknownOption(it)) }
    lintRoles(parsed.value("--module-dir"))
    return 0
}

/** The Role check, after `check 3-2` / `check 3-3` and as `lint`. Stops only when there is no definition to read or Gradle cannot evaluate it. */
internal fun ScriptContext.lintRoles(moduleDirArg: String?) {
    val module = resolveModuleDir(moduleDirArg)
    val definitionDir = requireDefinitionDir(module)
    val checkList = findWorkdir()?.resolve(CHECK_LIST_FILE)
    val data = checkList?.let { readJsonBlockOrNull(it, "checklist") }?.toTree().asMap() ?: JMap()
    val projectRoot = projectRoot()
    val prefs = data.mapOrEmpty("preferences")
    val root = projectRoot.resolve(module.dir).resolve("src/test/kotlin")
    val kinds = lintKinds(projectRoot)
    val definition = readLintDefinition(projectRoot, module, definitionDir)
    val findings = findLintProblems(definition, kinds, prefs)
    val uri = { path: Path -> fileUriOf(projectRoot.resolve(path).toAbsolutePath()) }

    if (findings.isEmpty()) {
        say(Messages.Lint.roleCheckNoRole(definition.roles.size))
        failOnBorrowedOneByOne(definition, uri)
        return
    }
    say("")
    say(Messages.Lint.roleCheckNeverFails)
    say(Messages.Lint.definition(uri(root)))
    printRoleFindings(findings, definition.roles.size, uri)
    printGroupAndNameFindings(findings, uri)
    say("==================================================================")
    failOnBorrowedOneByOne(definition, uri)
}

/** The one finding that fails the command (exit 1): it is printed after the rest of the report. */
private fun ScriptContext.failOnBorrowedOneByOne(definition: LintDefinition, uri: (Path) -> String) {
    if (!definition.borrowsOneByOne) return
    say("")
    say(Messages.LintNaming.definitionBorrowedOneByOne)
    for ((path, borrow) in definition.borrowSites.filter { it.second.member in BORROWED_DEFINITION_ROLES }) {
        say(Messages.LintNaming.borrowedAt(uri(path), borrow.line, borrow.member))
    }
    say(Messages.LintNaming.mergeIntoKatachiDefinition)
    die(Messages.LintNaming.definitionBorrowedOneByOneFails)
}
