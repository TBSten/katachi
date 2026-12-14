package me.tbsten.katachi.intellij.uitest.dialog

import me.tbsten.katachi.intellij.data.placement.PathPattern
import me.tbsten.katachi.intellij.data.placement.TemplatePlacementIndex
import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.presentation.dialog.GenerateDialogState
import me.tbsten.katachi.intellij.presentation.entry.EntryAvailability
import me.tbsten.katachi.intellij.presentation.entry.EntryOrigin
import me.tbsten.katachi.intellij.presentation.entry.GenerateDialogRequest
import me.tbsten.katachi.intellij.presentation.entry.NewMenuNode
import me.tbsten.katachi.intellij.presentation.entry.newMenuTreeOf
import me.tbsten.katachi.intellij.uitest.pbt.OriginPick
import java.nio.file.Path
import me.tbsten.katachi.intellij.uitest.pbt.DialogDefinition

private val moduleValuePool = listOf("home", "settings", "user", "fuga-piyo", "日本語")
private val otherValuePool = listOf("Home", "profile", "日本語", "Ab1", "user", "fuga-piyo", "x")

/**
 * Where a [DialogMachine]'s dialog is opened from: the file of a notification or the leaf of a New menu that [pick] names,
 * computed from the pool and the real [index], and whether the dialog opened on it.
 */
internal class DialogOpening(
    private val pick: OriginPick,
    private val definitions: List<DialogDefinition>,
    private val index: TemplatePlacementIndex,
    private val listedRows: () -> List<ModuleTemplate>,
) {
    private var rootOfOrigin: Path? = null
    private var leafRemaining: String? = null
    private var directorySegments: List<String> = emptyList()
    private val openingProblems = mutableListOf<String>()

    /** The file of a notification or the leaf of a New menu that the pick names, computed from the pool and the real index. */
    fun request(): GenerateDialogRequest {
        val candidates = definitions.flatMapIndexed { d, def ->
            def.pool.filter { it.isAvailable }.mapNotNull { model ->
                val file = model.detail?.files?.firstOrNull() ?: return@mapNotNull null
                // Below a module capture katachi describes, a file only fits in a module that exists, at
                // the path katachi gives it there; one of those modules, by the pick.
                val placement = file.modulePlacement
                val pattern = if (placement == null) {
                    file.pattern
                } else {
                    placement.modules.getOrNull(pick.values % placement.modules.size.coerceAtLeast(1))?.path ?: return@mapNotNull null
                }
                if (PathPattern.parse(pattern) == null) null else Triple(d, model, pattern)
            }
        }
        val (d, _, pattern) = candidates[pick.template % candidates.size]
        val root = definitions[d].module.linkedRootPath
        val segments = filledSegmentsOf(pattern, valuesFor(pattern, pick.values, moduleValuePool, otherValuePool), pick.form)
        rootOfOrigin = root
        return if (pick.editor) editorRequest(root, segments) else menuRequest(root, segments)
    }

    private fun editorRequest(root: Path, segments: List<String>): GenerateDialogRequest {
        val file = segments.fold(root) { path, segment -> path.resolve(segment) }
        val first = index.matchesForFile(file).firstOrNull()
        if (first == null) openingProblems += "the file $file of a template matches no template"
        val origin = EntryOrigin.EditorFile(file)
        return GenerateDialogRequest(origin, first?.id ?: listedRows().first().id, first?.decided.orEmpty())
    }

    private fun menuRequest(root: Path, segments: List<String>): GenerateDialogRequest {
        val depth = pick.depth % segments.size
        directorySegments = segments.take(depth)
        val directory = directorySegments.fold(root) { path, segment -> path.resolve(segment) }
        val leaves = leavesOf(newMenuTreeOf(EntryAvailability.Ready, index.matchesForDirectory(directory)))
        if (leaves.isEmpty()) openingProblems += "the directory $directory offers no template in the New menu"
        val leaf = leaves.getOrNull(pick.leaf % leaves.size.coerceAtLeast(1))
        leafRemaining = leaf?.match?.remainingPath
        return GenerateDialogRequest(EntryOrigin.NewMenuDirectory(directory), leaf?.match?.id ?: listedRows().first().id, leaf?.match?.decided.orEmpty())
    }

    private fun leavesOf(nodes: List<NewMenuNode>): List<NewMenuNode.Template> = nodes.flatMap {
        when (it) {
            is NewMenuNode.Definition -> leavesOf(it.children)
            is NewMenuNode.Group -> leavesOf(it.children)
            is NewMenuNode.Role -> leavesOf(it.children)
            is NewMenuNode.Template -> listOf(it)
            NewMenuNode.Loading -> emptyList()
        }
    }

    /** A notification opens on its own file; the New menu on a leaf's remaining path (issue 1, decision 21). */
    fun problemsOf(request: GenerateDialogRequest, s: GenerateDialogState, origin: EntryOrigin): List<String> {
        val problems = openingProblems.toMutableList()
        if (s.selectedTemplate != request.initialTemplate) problems += "opened on ${s.selectedTemplate.template}, not ${request.initialTemplate.template}"
        val unfilled = s.fields.filter { it.seeded && it.value != request.seeds[it.name] }
        if (unfilled.isNotEmpty()) problems += "seeded fields differ from the origin's: ${unfilled.map { it.name }}"
        if (s.fields.count { it.seeded } != request.seeds.size) problems += "${s.fields.count { it.seeded }} seeded fields for ${request.seeds}"
        if (pick.editor) {
            // Every capture of the file is an initial value, so the sample path is the file itself (decision 21).
            val file = (origin as EntryOrigin.EditorFile).path
            val relative = rootOfOrigin?.relativize(file)?.map { it.toString() }?.joinToString("/")
            if (s.targetPath != relative) problems += "the notification's sample path '${s.targetPath}' != the file '$relative'"
        } else {
            val prefix = directorySegments.joinToString("/")
            val expected = listOf(prefix, leafRemaining.orEmpty()).filter { it.isNotEmpty() }.joinToString("/")
            if (asMenuSpelling(s.targetPath) != expected) problems += "the New menu leaf's sample path '${asMenuSpelling(s.targetPath)}' != the directory plus the remaining path '$expected'"
        }
        return problems
    }
}
