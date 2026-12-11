package me.tbsten.katachi.intellij.ide

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.EDT
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskType
import com.intellij.openapi.externalSystem.service.internal.ExternalSystemProcessingManager
import com.intellij.openapi.externalSystem.service.project.manage.ProjectDataImportListener
import com.intellij.openapi.project.Project
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.KatachiToolWindowViewModel
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

// Follows the IDE's Gradle syncs (imports), and starts the first load once none runs: a load during one would read half-synced data.
internal class GradleImportWatcher(
    private val project: Project,
    private val scope: CoroutineScope,
    private val viewModel: KatachiToolWindowViewModel,
    importInProgress: (() -> Boolean)?,
) {
    private val importInProgress: () -> Boolean = importInProgress ?: ::platformImportInProgress

    private val importsRunning = AtomicInteger(0)

    private val ensureScheduled = AtomicBoolean(false)

    @Volatile private var ensureAfterImport = false

    /** Calls [onImportFinished] after each sync that finished and [onImportEnded] after each that ended either way, until [parent] is disposed. */
    fun listen(parent: Disposable, onImportEnded: () -> Unit, onImportFinished: () -> Unit) {
        project.messageBus.connect(parent).subscribe(
            ProjectDataImportListener.TOPIC,
            object : ProjectDataImportListener {
                override fun onImportStarted(projectPath: String?) {
                    importsRunning.incrementAndGet()
                }

                override fun onImportFinished(projectPath: String?) {
                    importEnded(onImportEnded)
                    onImportFinished()
                    if (ensureAfterImport) ensureLoaded()
                }

                override fun onImportFailed(projectPath: String?, t: Throwable) {
                    importEnded(onImportEnded)
                    if (ensureAfterImport) ensureLoaded()
                }
            },
        )
    }

    fun ensureLoaded() {
        if (viewModel.loadStarted.value) return
        // Many calls while one hop is queued make that one hop.
        if (!ensureScheduled.compareAndSet(false, true)) return
        scope.launch(Dispatchers.EDT) {
            ensureScheduled.set(false)
            if (importing()) {
                ensureAfterImport = true
                return@launch
            }
            ensureAfterImport = false
            viewModel.dispatch(KatachiIntent.EnsureLoaded)
        }
    }

    private fun importing(): Boolean = importsRunning.get() > 0 || importInProgress()

    private fun importEnded(onImportEnded: () -> Unit) {
        importsRunning.updateAndGet { (it - 1).coerceAtLeast(0) }
        onImportEnded()
    }

    private fun platformImportInProgress(): Boolean = sdkCall("ask whether Gradle is importing") {
        ExternalSystemProcessingManager.getInstance().hasTaskOfTypeInProgress(ExternalSystemTaskType.RESOLVE_PROJECT, project)
    }.getOrNull() == true
}
