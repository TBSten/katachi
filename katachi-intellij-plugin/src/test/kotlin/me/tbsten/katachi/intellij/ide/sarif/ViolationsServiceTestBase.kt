package me.tbsten.katachi.intellij.ide.sarif

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.replaceService
import me.tbsten.katachi.intellij.data.NioProjectFileSystem
import me.tbsten.katachi.intellij.data.sarif.ViolationsStore
import me.tbsten.katachi.intellij.ide.definition.DefinitionServiceTestBase
import me.tbsten.katachi.intellij.ide.definition.KatachiDefinitionService
import me.tbsten.katachi.intellij.model.ViolationsState
import me.tbsten.katachi.intellij.testing.SarifResult
import me.tbsten.katachi.intellij.testing.sarifText
import java.nio.file.Files
import java.nio.file.Path

internal abstract class ViolationsServiceTestBase : DefinitionServiceTestBase() {
    internal lateinit var violations: KatachiViolationsService

    internal val missing = mutableListOf<String>()

    internal val reports: Path get() = root.resolve("arch/build/reports/katachi")

    internal fun installViolations() {
        install()
        loaded()
        val store = ViolationsStore(
            scope = scope,
            runner = projectService.gradleRunner,
            fileSystem = NioProjectFileSystem,
            modules = { projectService.viewModel.definitionModules },
            retryDelayMillis = 100,
            onSarifMissing = { missing += it.gradlePath },
        )
        violations = KatachiViolationsService(project, store)
        project.replaceService(KatachiViolationsService::class.java, violations, testRootDisposable)
    }

    internal fun idle(millis: Long) {
        val until = System.currentTimeMillis() + millis
        PlatformTestUtil.waitWithEventsDispatching({ "" }, { System.currentTimeMillis() >= until }, 10)
    }

    internal fun sarif(vararg uris: String) = sarifText(root, uris.map { SarifResult("UnexpectedFile", it) })

    /**
     * Gradle writes [text] behind the IDE's back; the VFS refresh delivers the event, as ExternalSystem's refresh does.
     * The directory is known to the VFS first, as an IDE that shows `build/` has it: the VFS reports a new child only
     * of a directory whose children it has loaded.
     */
    internal fun gradleWrites(relative: String, text: String) {
        val path = reports.resolve(relative)
        Files.createDirectories(path.parent)
        LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path.parent)?.children
        Files.writeString(path, text)
        LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path)?.let { VfsUtil.markDirtyAndRefresh(false, false, false, it) }
    }

    internal fun waitViolations(what: String, condition: (ViolationsState) -> Boolean): ViolationsState {
        PlatformTestUtil.waitWithEventsDispatching({ "$what: ${violations.state.value}" }, { condition(violations.state.value) }, 10)
        return violations.state.value
    }

    internal fun installForActions() {
        install()
        project.replaceService(KatachiDefinitionService::class.java, definition, testRootDisposable)
        violations = KatachiViolationsService(project, scope)
        project.replaceService(KatachiViolationsService::class.java, violations, testRootDisposable)
    }

    /** Find Action's `katachi.RunCheck`, with [file] selected in the editor if any. */
    internal fun runCheckAction(file: VirtualFile? = null) {
        val action = ActionManager.getInstance().getAction(RunCheckAction.ID)
        val context = SimpleDataContext.builder().add(CommonDataKeys.PROJECT, project).apply { file?.let { add(CommonDataKeys.VIRTUAL_FILE, it) } }.build()
        action.actionPerformed(TestActionEvent.createTestEvent(action, context))
    }

    internal fun waitUntil(what: String, condition: () -> Boolean) {
        PlatformTestUtil.waitWithEventsDispatching({ what }, condition, 10)
    }
}
