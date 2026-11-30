package me.tbsten.katachi.intellij.ide.notification

import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.ui.EditorNotificationPanel
import com.intellij.util.ui.UIUtil
import java.nio.file.Path
import javax.swing.JLabel
import me.tbsten.katachi.intellij.ide.KatachiSettings

internal abstract class NoRoleNotificationTestBase : NoRoleTestBase() {
    internal val settings get() = KatachiSettings.getInstance(project)

    internal fun labelTooltips(panel: EditorNotificationPanel): List<String?> =
        UIUtil.findComponentsOfType(panel, JLabel::class.java).map { it.toolTipText }

    internal fun fileAt(path: Path) =
        LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path) ?: throw AssertionError("not in the VFS: $path")
}
