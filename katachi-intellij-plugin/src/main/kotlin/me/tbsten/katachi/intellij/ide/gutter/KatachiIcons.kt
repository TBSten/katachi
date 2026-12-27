package me.tbsten.katachi.intellij.ide.gutter

import com.intellij.icons.AllIcons
import com.intellij.openapi.util.IconLoader
import com.intellij.util.ui.EmptyIcon
import me.tbsten.katachi.intellij.ide.sdkCall
import me.tbsten.katachi.intellij.presentation.gutter.MenuIcon
import javax.swing.Icon

// 12x12 is the gutter icon size; the platform picks the `_dark` file under a dark theme.
internal object KatachiIcons {
    val gutter: Icon by lazy { gutterIcon("/icons/gutter/katachi.svg") }

    /** The red one, for a declaration the check rejects. */
    val gutterRejected: Icon by lazy { gutterIcon("/icons/gutter/katachiRejected.svg") }

    /** The 16x16 katachi icon of the tool window, for the run configuration of a `*.katachi.kts` (KATACHI-100). */
    val tool: Icon by lazy {
        sdkCall("load the katachi icon") { IconLoader.getIcon("/icons/katachi.svg", KatachiIcons::class.java) }
            .getOrElse { EmptyIcon.ICON_16 }
    }

    /** The platform's own icon of what a menu row does, so that the menu reads like the other menus of the IDE. */
    fun of(icon: MenuIcon?): Icon? = when (icon) {
        MenuIcon.GoTo -> AllIcons.Actions.Forward
        MenuIcon.OpenFile -> AllIcons.FileTypes.Any_type
        MenuIcon.New -> AllIcons.General.Add
        MenuIcon.RunCheck -> AllIcons.Actions.Execute
        MenuIcon.Reload -> AllIcons.Actions.Refresh
        MenuIcon.ToolWindow -> tool
        null -> null
    }

    private fun gutterIcon(path: String): Icon =
        sdkCall("load the katachi gutter icon $path") { IconLoader.getIcon(path, KatachiIcons::class.java) }.getOrElse { EmptyIcon.create(GUTTER_ICON_SIZE) }

    private const val GUTTER_ICON_SIZE = 12
}
