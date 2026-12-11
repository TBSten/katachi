package me.tbsten.katachi.intellij.ide

import com.intellij.openapi.project.Project
import me.tbsten.katachi.intellij.data.NioProjectFileSystem
import me.tbsten.katachi.intellij.data.ProjectFileSystem
import me.tbsten.katachi.intellij.data.detect.SyncedProjectSource
import me.tbsten.katachi.intellij.data.gradle.GradleActivity
import me.tbsten.katachi.intellij.data.gradle.GradleTaskRunner
import me.tbsten.katachi.intellij.data.placement.TemplatePlacementIndex
import me.tbsten.katachi.intellij.model.DescriptionSnapshot
import me.tbsten.katachi.intellij.presentation.IdeEffects
import me.tbsten.katachi.intellij.presentation.entry.EntryEffects

internal data class KatachiPorts(
    val syncedProject: SyncedProjectSource,
    val runner: GradleTaskRunner,
    val fileSystem: ProjectFileSystem,
    val effects: IdeEffects,
    val entryEffects: EntryEffects? = null,
    val importInProgress: (() -> Boolean)? = null,
    val refreshNotifications: (() -> Unit)? = null,
    val buildIndex: ((List<DescriptionSnapshot>) -> TemplatePlacementIndex)? = null,
    val gradleActivity: GradleActivity? = null,
    val autoReloadDelayMillis: Long = AutoReload.AUTO_RELOAD_DELAY_MILLIS,
    val ownSave: OwnSaveMark = OwnSaveMark(),
) {
    companion object {
        fun of(project: Project): KatachiPorts {
            val ownSave = OwnSaveMark()
            return KatachiPorts(
                syncedProject = ProjectDataModuleSource(project),
                runner = ExternalSystemGradleTaskRunner(project),
                fileSystem = NioProjectFileSystem,
                effects = IdeEffectsImpl(project, ownSave),
                ownSave = ownSave,
            )
        }
    }
}
