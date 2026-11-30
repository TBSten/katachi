package me.tbsten.katachi.intellij.ide

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.vfs.LocalFileSystem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import me.tbsten.katachi.intellij.data.gradle.GradleRunListener
import me.tbsten.katachi.intellij.data.gradle.GradleRunOutcome
import me.tbsten.katachi.intellij.data.gradle.GradleRunRequest
import me.tbsten.katachi.intellij.data.gradle.GradleTaskRunner
import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.model.templatesOf
import java.nio.file.Path

internal abstract class GenerationFromEntryFailureTestBase : GenerationFromEntryTestBase() {
    @OptIn(ExperimentalCoroutinesApi::class)

    /** [spec] as the service loaded it. */
    internal fun templateOf(spec: String): ModuleTemplate =
        templatesOf(service.viewModel.state.value.snapshots).first { it.template.template == spec }

    /** Types [text] at the end of [path]'s Document on the EDT, without saving: the user editing meanwhile. */
    internal fun typeInto(path: Path, text: String) {
        ApplicationManager.getApplication().invokeAndWait {
            val file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path) ?: throw AssertionError("not in VFS: $path")
            val document = FileDocumentManager.getInstance().getDocument(file) ?: throw AssertionError("no document: $path")
            WriteCommandAction.runWriteCommandAction(project) { document.insertString(document.textLength, text) }
        }
    }

    /** Runs [meanwhile] before the second load (the reload for the generation) reaches [delegate]. */
    internal class DuringReload(private val delegate: DiskGradleRunner, private val meanwhile: () -> Unit) : GradleTaskRunner {
        override suspend fun run(request: GradleRunRequest, listener: GradleRunListener): GradleRunOutcome {
            if (delegate.loadRequests.size == 1 && !request.tasks.single().taskPath.endsWith(":katachiTemplate")) meanwhile()
            return delegate.run(request, listener)
        }
    }
}
