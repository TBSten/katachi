package me.tbsten.katachi.intellij.ide

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.EDT
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.ui.EditorNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.tbsten.katachi.intellij.data.ProjectFileSystem
import me.tbsten.katachi.intellij.data.generate.GenerationCatalogPort
import me.tbsten.katachi.intellij.data.generate.GenerationCatalogReload
import me.tbsten.katachi.intellij.data.generate.HeadlessGeneration
import me.tbsten.katachi.intellij.data.generate.SingleFileGeneration
import me.tbsten.katachi.intellij.data.generate.SingleFileGenerationRequest
import me.tbsten.katachi.intellij.data.generate.SingleFileGenerationResult
import me.tbsten.katachi.intellij.data.gradle.GradleActivity
import me.tbsten.katachi.intellij.data.gradle.GradleTaskRunner
import me.tbsten.katachi.intellij.data.gradle.SerialGradleTaskRunner
import me.tbsten.katachi.intellij.data.load.LoadResult
import me.tbsten.katachi.intellij.data.placement.PlacementIndexState
import me.tbsten.katachi.intellij.data.placement.TemplatePlacementIndex
import me.tbsten.katachi.intellij.data.placement.placementRootOf
import me.tbsten.katachi.intellij.data.watch.FileChanges
import me.tbsten.katachi.intellij.data.watch.WatchedModule
import me.tbsten.katachi.intellij.ide.definition.DeclarationSiteResolver
import me.tbsten.katachi.intellij.ide.definition.DefinitionStatePublisher
import me.tbsten.katachi.intellij.ide.definition.RefreshReason
import me.tbsten.katachi.intellij.ide.entry.EntryEffectsImpl
import me.tbsten.katachi.intellij.model.DefinitionErrors
import me.tbsten.katachi.intellij.model.DefinitionState
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.answer
import me.tbsten.katachi.intellij.presentation.FormState
import me.tbsten.katachi.intellij.presentation.IdeEffects
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.KatachiScreenState
import me.tbsten.katachi.intellij.presentation.KatachiToolWindowViewModel
import me.tbsten.katachi.intellij.presentation.ViewState
import me.tbsten.katachi.intellij.presentation.entry.EntryEffects
import me.tbsten.katachi.intellij.presentation.entry.EntryGenerationLedger
import java.nio.file.Path

// Created lazily so a project nobody looks at never runs Gradle.
@Service(Service.Level.PROJECT)
internal class KatachiProjectService(
    private val project: Project,
    val scope: CoroutineScope,
    ports: KatachiPorts,
) : Disposable, GenerationCatalogPort {
    @Suppress("unused") // Called by the platform.
    constructor(project: Project, scope: CoroutineScope) : this(project, scope, KatachiPorts.of(project))

    private val settings: KatachiSettings? = sdkCall("read the katachi settings") { KatachiSettings.getInstance(project) }.getOrNull()

    val gradleActivity: GradleActivity = ports.gradleActivity ?: GradleActivity()

    val gradleRunner: GradleTaskRunner = SerialGradleTaskRunner(ports.runner, gradleActivity)

    private val fileSystem: ProjectFileSystem = ports.fileSystem
    private val ownSave: OwnSaveMark = ports.ownSave
    private val effects: IdeEffects = ports.effects

    private val indexPublisher = PlacementIndexPublisher(
        buildIndex = ports.buildIndex ?: { snapshots -> TemplatePlacementIndex.build(snapshots) { placementRootOf(it, fileSystem) } },
        refreshNotifications = ports.refreshNotifications ?: ::updateAllNotifications,
    )

    val ledger: EntryGenerationLedger = EntryGenerationLedger()

    val entryEffects: EntryEffects = ports.entryEffects ?: EntryEffectsImpl(project)

    val placementIndex: StateFlow<PlacementIndexState> = indexPublisher.state

    val viewModel: KatachiToolWindowViewModel = KatachiToolWindowViewModel(
        scope = scope,
        syncedProject = ports.syncedProject,
        runner = gradleRunner,
        fileSystem = ports.fileSystem,
        effects = effects,
        initial = KatachiScreenState(
            form = settings?.let { FormState(onExisting = it.onExisting) } ?: FormState(),
            view = settings?.let { ViewState(collapsedModules = it.collapsedModules) } ?: ViewState(),
        ),
        loadsWithoutUser = { settings.loadsWithoutUser() },
        candidateLister = IdeDirectoryLister(project),
    )

    private val definitionPublisher = DefinitionStatePublisher(scope, viewModel, loadsWithoutUser = { settings.loadsWithoutUser() })

    val definitions: StateFlow<DefinitionState> = definitionPublisher.state

    val definitionErrors: StateFlow<DefinitionErrors> = definitionPublisher.errors

    val siteResolver: DeclarationSiteResolver = DeclarationSiteResolver(project, scope)

    private val autoReload = AutoReload(scope, viewModel.state, gradleActivity, ports.autoReloadDelayMillis) {
        withContext(Dispatchers.EDT) { viewModel.reloadIfIdle() }
    }

    val isAutoReloadPending: Boolean get() = autoReload.isPending

    val entryGeneration: SingleFileGeneration = SingleFileGeneration(effects, gradleRunner, fileSystem, this, ledger)

    val headlessGeneration: HeadlessGeneration =
        HeadlessGeneration(gradleRunner, fileSystem, this, effects, otherGenerationRunning = { viewModel.isGenerating || entryGeneration.isRunning })

    /** Whether any generation runs: the tool window's, an entry's or one over MCP. */
    val isGenerationRunning: Boolean get() = viewModel.isGenerating || entryGeneration.isRunning || headlessGeneration.isRunning

    fun generateFromEntry(request: SingleFileGenerationRequest): Deferred<SingleFileGenerationResult> =
        scope.async(Dispatchers.Default) {
            entryGeneration.run(request).also { result ->
                if (result is SingleFileGenerationResult.Refused) effects.notifyEntryGenerationRefused(result.refusal)
            }
        }

    private val syncedModules = SyncedDefinitionModules(ports.syncedProject)

    private val imports = GradleImportWatcher(project, scope, viewModel, ports.importInProgress)

    init {
        // Without it the automatic reload waits only for this plugin's own builds (design U-12).
        if (ports.gradleActivity == null) watchIdeGradle(project, gradleActivity, this)
        // Without it the list does not follow a Gradle sync; ⟳ still reloads it.
        sdkCall("listen to Gradle syncs") {
            imports.listen(this, onImportEnded = syncedModules::forget) {
                siteResolver.invalidateRoots()
                dispatchOnEdt(KatachiIntent.SyncCompleted)
            }
        }
        indexPublisher.follow(scope, viewModel)
        settings?.followForm(scope, viewModel)
    }

    fun onFilesChanged(changes: FileChanges) {
        // A directory created or removed changes the candidates of the capture fields on screen (design 3.3). This is called
        // inside the VFS's write action: the roots are looked up on the disk, so leave it (the ViewModel is thread-safe there).
        if (changes.projectChanged) scope.launch { viewModel.onFilesChanged() }
        if (changes.definitionChanged.isEmpty() || ownSave.isSaving || viewModel.definitionModules.isEmpty()) return
        dispatchOnEdt(KatachiIntent.DefinitionChanged)
        definitionPublisher.markStale()
        siteResolver.invalidate(changes.definitionChanged)
        if (changes.testSourcesChanged.isEmpty() || !settings.reloadsOnSave() || !viewModel.loadStarted.value) return
        autoReload.schedule()
    }

    fun refreshDefinition(reason: RefreshReason) {
        dispatchOnEdt(if (reason == RefreshReason.SyncCompleted) KatachiIntent.SyncCompleted else KatachiIntent.Reload)
    }

    fun watchedModules(): List<WatchedModule> = definitionModules().map { WatchedModule(it, siteResolver.testRootsOf(it)) }

    fun definitionModules(): List<KatachiModule> = viewModel.definitionModules.ifEmpty { syncedModules.get() }

    fun projectRoots(): List<Path> {
        val answered = definitions.value.answer?.definitions.orEmpty().mapNotNull { it.definition?.projectRoot }
        return answered.ifEmpty { definitionModules().map { it.linkedRootPath }.distinct() }
    }

    fun ensureLoaded() = imports.ensureLoaded()

    override fun registerOwnWrite(path: Path) = viewModel.registerOwnWrite(path)

    /** The definitions once the read running now (if any) has settled. */
    suspend fun settledDefinitions(): DefinitionState = definitionPublisher.settled()

    override suspend fun reloadForGeneration(module: KatachiModule): GenerationCatalogReload =
        when (val result = viewModel.reloadForGeneration(module)) {
            is LoadResult.Failed -> GenerationCatalogReload.Failed(result.failure)
            is LoadResult.Loaded -> {
                val snapshots = viewModel.state.value.snapshots
                GenerationCatalogReload.Reloaded(snapshots, indexPublisher.publishNow(snapshots))
            }
        }

    private fun updateAllNotifications() {
        if (!project.isDisposed) EditorNotifications.getInstance(project).updateAllNotifications()
    }

    // The ViewModel is driven from the EDT only; IDE listeners may call from anywhere.
    private fun dispatchOnEdt(intent: KatachiIntent) {
        scope.launch(Dispatchers.EDT) { viewModel.dispatch(intent) }
    }

    override fun dispose() = Unit

    companion object {
        fun getInstance(project: Project): KatachiProjectService = project.service()
    }
}
