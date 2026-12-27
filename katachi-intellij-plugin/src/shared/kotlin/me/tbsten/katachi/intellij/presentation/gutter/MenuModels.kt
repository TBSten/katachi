package me.tbsten.katachi.intellij.presentation.gutter

import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DeclarationVerdict

/**
 * The menu of a ◆. The title says how the declaration was judged; every row says what choosing it does, under a heading that
 * says what it is about: this declaration, each role, the whole project (KATACHI-598).
 */
internal object MenuModels {
    fun build(input: MenuInput, availability: MenuAvailability, strings: GutterStrings): MenuModel {
        val needsReloadToSee = input.roles.any { it.explanation == BoundExplanation.NotComputed }
        val items = mutableListOf<MenuItem>()
        if (input.stale && !needsReloadToSee) items += reloadRow(strings.reload, availability)
        items += section(strings.declarationSection, declarationRows(input, needsReloadToSee, availability, strings))
        items += section(strings.missingSection(input.roles.sumOf { it.missing.size }), missingRows(input, strings))
        for (role in input.roles) items += section(roleHeading(role, strings), roleItems(input, role, strings))
        items += section(strings.projectSection, listOf(runCheckRow(input, availability, strings)))
        return MenuModel(titleOf(input, strings), items)
    }

    private fun section(title: String, items: List<MenuItem>): List<MenuItem> =
        if (items.isEmpty()) emptyList() else listOf(MenuItem.Section(title)) + items

    private fun titleOf(input: MenuInput, strings: GutterStrings): String {
        val state = stateOf(input.roles.mapNotNull { it.explanation }, strings) ?: return input.subject
        return "$state${if (input.stale) strings.staleSuffix else ""} — ${input.subject}"
    }

    /** The check fails when any one role rejects the declaration, so a rejection is said before anything else. */
    private fun stateOf(explanations: List<BoundExplanation>, strings: GutterStrings): String? {
        if (explanations.isEmpty()) return null
        val judged = explanations.filterIsInstance<BoundExplanation.Explained>().map { it.declaration }
        val unknown = judged.firstNotNullOfOrNull { it.verdict as? DeclarationVerdict.Unknown }
        val rejectedMembers = judged.maxOfOrNull { it.violatingMemberCount } ?: 0
        return when {
            judged.any { it.verdict.isRejected } -> strings.stateRejected
            judged.size < explanations.size -> strings.stateNotComputed
            unknown != null -> strings.stateJudgedByNewer(unknown.jsonName)
            rejectedMembers > 0 -> strings.stateMembersRejected(rejectedMembers)
            else -> strings.stateAllowed
        }
    }

    private fun declarationRows(input: MenuInput, needsReloadToSee: Boolean, availability: MenuAvailability, strings: GutterStrings): List<MenuItem.Row> {
        val rules = input.roles.mapNotNull { role -> ruleRow(input, role, strings) }
        return if (needsReloadToSee) listOf(reloadRow(strings.menuReloadToSee, availability)) + rules else rules
    }

    private fun ruleRow(input: MenuInput, role: RoleMenuInput, strings: GutterStrings): MenuItem.Row? {
        val declaration = (role.explanation as? BoundExplanation.Explained)?.declaration ?: return null
        val first = declaration.rules.firstOrNull()
        val more = if (declaration.rules.size > 1) " +${declaration.rules.size - 1}" else ""
        val rule = (first?.text ?: strings.unrecordedRule) + more
        val (text, site) = when (declaration.verdict) {
            DeclarationVerdict.Allowed, DeclarationVerdict.AllowedByAnythingElse -> strings.goToAllowingRule(rule) to first?.declaredAt
            DeclarationVerdict.Prohibited -> strings.goToProhibitingRule(rule) to first?.declaredAt
            DeclarationVerdict.Mismatched -> strings.goToMismatchedRule(rule) + declaration.difference?.let { " — $it" }.orEmpty() to first?.declaredAt
            DeclarationVerdict.Unexpected -> strings.goToAllowList to role.constraintSite
            is DeclarationVerdict.Unknown -> return null
        }
        return siteRow(input, underRole(input, role, text, strings), site, strings)
    }

    private fun missingRows(input: MenuInput, strings: GutterStrings): List<MenuItem.Row> = input.roles.flatMap { role ->
        role.missing.map { rule -> siteRow(input, underRole(input, role, strings.goToRule(rule.text), strings), rule.declaredAt, strings) }
    }

    /** With several roles, the rows above the headings of the roles say whose rule they go to. */
    private fun underRole(input: MenuInput, role: RoleMenuInput, text: String, strings: GutterStrings): String =
        if (input.roles.size > 1) strings.underRole(text, role.role.qualifiedName) else text

    /** A row that opens [site] of the definition; it cannot be chosen when the site was not recorded or was not found. */
    private fun siteRow(input: MenuInput, text: String, site: DeclarationSiteRef?, strings: GutterStrings): MenuItem.Row {
        if (site == null) return MenuItem.Row(strings.siteNotRecorded(text), icon = MenuIcon.GoTo)
        val reason = input.unresolved[site]
        return MenuItem.Row(
            text,
            trailing = if (reason == null) "${site.fileName}:${site.line}" else strings.declarationNotFound(reason),
            target = MenuTarget.Site(input.module.id, site),
            enabled = reason == null,
            icon = MenuIcon.GoTo,
        )
    }

    private fun roleHeading(role: RoleMenuInput, strings: GutterStrings): String {
        val what = (role.role.title ?: role.role.summary)?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() && it != role.role.name }
        return strings.roleSection(role.role.qualifiedName) + what?.let { " — $it" }.orEmpty()
    }

    private fun roleItems(input: MenuInput, role: RoleMenuInput, strings: GutterStrings): List<MenuItem> = listOfNotNull(
        siteRow(input, strings.goToRole, role.role.declaredAt, strings),
        siblingsItem(role, input.stale, strings),
        newItem(input, role, strings),
    )

    /** The files the definition listed. A file made since is not among them, which the row says while the answer is [stale]. */
    private fun siblingsItem(role: RoleMenuInput, stale: Boolean, strings: GutterStrings): MenuItem? {
        val siblings = role.siblings
        if (siblings.files.isEmpty()) return null
        val rows = siblings.files.map { path ->
            MenuItem.Row(SiblingFiles.nameOf(path), SiblingFiles.shortDirectory(SiblingFiles.parentOf(path)), MenuTarget.OpenFile(role.projectRoot.resolve(path)))
        }
        val more = if (siblings.more > 0) listOf(MenuItem.Row(strings.moreSiblings(siblings.more))) else emptyList()
        return MenuItem.Submenu(strings.openSibling(siblings.files.size + siblings.more, stale), rows + more, MenuIcon.OpenFile)
    }

    private fun newItem(input: MenuInput, role: RoleMenuInput, strings: GutterStrings): MenuItem? {
        val rows = role.templates.map { MenuItem.Row(it.label, target = MenuTarget.Generate(it.id, input.file)) }
        return when (rows.size) {
            0 -> null
            1 -> rows.single().copy(text = strings.newFromTemplate, icon = MenuIcon.New)
            else -> MenuItem.Submenu(strings.newFromTemplate, rows, MenuIcon.New)
        }
    }

    private fun runCheckRow(input: MenuInput, availability: MenuAvailability, strings: GutterStrings) = MenuItem.Row(
        if (availability.checkRunning) strings.checking else strings.runCheck(input.module.taskPath("test")),
        target = MenuTarget.RunCheck,
        enabled = availability.runCheck && !availability.checkRunning,
        icon = MenuIcon.RunCheck,
    )

    private fun reloadRow(text: String, availability: MenuAvailability) =
        MenuItem.Row(text, target = MenuTarget.Refresh, enabled = availability.refresh, icon = MenuIcon.Reload)
}
