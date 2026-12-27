package me.tbsten.katachi.intellij.presentation.gutter

import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.ModuleId
import me.tbsten.katachi.intellij.model.RoleModel
import me.tbsten.katachi.intellij.model.RuleRef
import me.tbsten.katachi.intellij.model.TemplateId
import java.nio.file.Path

/** What a menu row does when it is chosen. The IDE side turns it into a call. */
internal sealed interface MenuTarget {
    /** Opens the line of a definition's file ([module] decides which definition's source roots to look in). */
    data class Site(val module: ModuleId, val site: DeclarationSiteRef) : MenuTarget

    /** Opens the file at [path] (absolute). */
    data class OpenFile(val path: Path) : MenuTarget

    /** Opens the generate dialog on [template], started from [file] (the file of the gutter, absolute). */
    data class Generate(val template: TemplateId, val file: Path) : MenuTarget

    /** The foundation's `katachi.RunCheck`. */
    data object RunCheck : MenuTarget

    /** The foundation's `katachi.RefreshDefinition`. */
    data object Refresh : MenuTarget
}

/** The picture left of a row: what choosing it does. The IDE side turns it into one of the platform's icons. */
internal enum class MenuIcon { GoTo, OpenFile, New, RunCheck, Reload, ToolWindow }

/** One thing in the menu. */
internal sealed interface MenuItem {
    /** A line to choose. [enabled] is `false` when it cannot be chosen now ([target] is `null` for a line that is only text). */
    data class Row(
        val text: String,
        val trailing: String? = null,
        val target: MenuTarget? = null,
        val enabled: Boolean = target != null,
        val icon: MenuIcon? = null,
    ) : MenuItem

    /** A heading over the rows below it. */
    data class Section(val title: String) : MenuItem

    /** A line that opens [rows]. */
    data class Submenu(val text: String, val rows: List<Row>, val icon: MenuIcon? = null) : MenuItem
}

/** The menu of a ◆ (design 2.3): [title] over [items], in the order to show them. */
internal data class MenuModel(val title: String, val items: List<MenuItem>) {
    /** The definition sites the rows open: the IDE resolves them before the menu is shown. */
    val sites: Set<MenuTarget.Site>
        get() = rows().mapNotNull { it.target as? MenuTarget.Site }.toSet()

    /** Every row, the ones of sub menus included. */
    fun rows(): List<MenuItem.Row> = items.flatMap { item ->
        when (item) {
            is MenuItem.Row -> listOf(item)
            is MenuItem.Submenu -> item.rows
            else -> emptyList()
        }
    }

    companion object {
        /**
         * The menu for [input]. [availability] is read at the moment the ◆ is pressed (a check may be running now); the rest of
         * [input] was captured when the ◆ was drawn.
         *
         * ```kotlin
         * val menu = MenuModel.of(MenuInputs.of(mark, fileRoles), MenuAvailability(runCheck = true, refresh = true, checkRunning = false), strings)
         * menu.title         // "Allowed — class HealthService"
         * menu.items.first() // the heading "This declaration", over the row that goes to the rule that allows it
         * ```
         */
        fun of(input: MenuInput, availability: MenuAvailability, strings: GutterStrings): MenuModel = MenuModels.build(input, availability, strings)
    }
}

/** What can be chosen right now, read when the menu is opened. */
internal data class MenuAvailability(
    /** The IDE has the `katachi.RunCheck` action. */
    val runCheck: Boolean,
    /** The IDE has the `katachi.RefreshDefinition` action. */
    val refresh: Boolean,
    /** The module's check is running ([`ViolationsService.runningChecks`]). */
    val checkRunning: Boolean,
)

/** One template [Role]'s menu offers: the row's text is [label] (the title, else the specifier). */
internal data class TemplateChoice(val id: TemplateId, val label: String)

/** One role's part of a menu: everything the rows need, captured when the ◆ was drawn. */
internal data class RoleMenuInput(
    val role: RoleModel,
    /** What allowed the declaration under this role; `null` for a ◆ of the file. */
    val explanation: BoundExplanation?,
    /** Where this role's `ktFileContent {` was written. */
    val constraintSite: DeclarationSiteRef?,
    /** The required lines no declaration of the file matched. */
    val missing: List<RuleRef>,
    val siblings: SiblingFiles,
    /** The directory [siblings] are relative to. */
    val projectRoot: Path,
    val templates: List<TemplateChoice>,
)

/** What [MenuModel.of] reads of one ◆. */
internal data class MenuInput(
    /** `class HealthService` for a ◆ of a declaration, `HealthRepository.kt — data.Repository` for the one ◆ of a file. */
    val subject: String,
    /** The file the ◆ is in, absolute. */
    val file: Path,
    val module: KatachiModule,
    /** The explanations may be older than the file or the definition (the ◆'s `(stale)`). */
    val stale: Boolean,
    val roles: List<RoleMenuInput>,
    /** The definition sites that could not be found, with the reason: their rows cannot be chosen. */
    val unresolved: Map<DeclarationSiteRef, String> = emptyMap(),
)
