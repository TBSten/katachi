package me.tbsten.katachi.intellij.ide.authoring.errors

import com.intellij.openapi.extensions.impl.ExtensionPointImpl
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.EditorTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.EditorNotificationProvider
import com.intellij.ui.EditorNotifications
import com.intellij.ui.EditorNotificationsImpl
import com.intellij.ui.HyperlinkLabel
import com.intellij.util.ui.UIUtil
import me.tbsten.katachi.intellij.ide.KatachiBundle
import me.tbsten.katachi.intellij.testing.AnnotationFixtures

internal abstract class DefinitionErrorNotificationTestBase : DefinitionErrorTestBase() {
    internal lateinit var banner: DefinitionErrorNotificationProvider

    internal val details: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())

    override fun setUp() {
        super.setUp()
        banner = DefinitionErrorNotificationProvider({ ports() }) { _, text -> details += text }
    }

    internal fun editorOf(file: VirtualFile): FileEditor {
        val editor = FileEditorManager.getInstance(project).openFile(file, true).single()
        EditorTestUtil.waitForLoading((editor as TextEditor).editor)
        return editor
    }

    /** A second test source of the definition module, open in an editor. */
    internal fun otherSource(): Pair<VirtualFile, FileEditor> {
        val file = myFixture.addFileToProject("Other.kt", "// other\n").virtualFile
        definitions.holdDefinitionFile(file, AnnotationFixtures.MODULE)
        return file to editorOf(file)
    }

    internal fun panelOf(file: VirtualFile, editor: FileEditor): EditorNotificationPanel? =
        banner.collectNotificationData(project, file)?.apply(editor) as EditorNotificationPanel?

    internal val EditorNotificationPanel.links: List<HyperlinkLabel> get() = UIUtil.findComponentsOfType(this, HyperlinkLabel::class.java)

    internal fun EditorNotificationPanel.link(key: String): HyperlinkLabel =
        links.firstOrNull { it.text == KatachiBundle.message(key) } ?: throw AssertionError("No link ${KatachiBundle.message(key)} among ${links.map { it.text }}")

    /** The platform's own notification machinery over [banner], with a rejected definition shown in [otherSource]'s editor. */
    internal fun bannerShownAfter(change: () -> Unit): Boolean {
        @Suppress("UNCHECKED_CAST")
        (EditorNotificationProvider.EP_NAME.getPoint(project) as ExtensionPointImpl<EditorNotificationProvider>).maskAll(listOf(banner), testRootDisposable, true)
        val notifications = EditorNotifications.getInstance(project) as EditorNotificationsImpl
        openDefinition()
        val (_, editor) = otherSource()
        rejected(mistake(4))
        refresherWatch.reset()
        notifications.updateAllNotifications()
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        notifications.completeAsyncTasks()
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertTrue("the banner is shown once the mistake is known", notifications.getNotificationPanels(editor).keys.any { it == DefinitionErrorNotificationProvider::class.java })

        change()
        refresherWatch.settle()
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        notifications.completeAsyncTasks()
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        return notifications.getNotificationPanels(editor).keys.any { it == DefinitionErrorNotificationProvider::class.java }
    }
}
