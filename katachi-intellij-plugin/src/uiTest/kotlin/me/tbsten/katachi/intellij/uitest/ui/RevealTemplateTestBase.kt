package me.tbsten.katachi.intellij.uitest.ui

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import me.tbsten.katachi.intellij.data.placement.TemplatePlacementIndex
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.model.TemplateModel
import me.tbsten.katachi.intellij.presentation.JapaneseKatachiStrings
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.uiStateOf
import me.tbsten.katachi.intellij.presentation.entry.EditorNotificationMemory
import me.tbsten.katachi.intellij.presentation.entry.EntryAvailability
import me.tbsten.katachi.intellij.presentation.entry.EntrySettings
import me.tbsten.katachi.intellij.presentation.entry.FileContentState
import me.tbsten.katachi.intellij.presentation.entry.NotificationDecision
import me.tbsten.katachi.intellij.presentation.entry.NotificationInput
import me.tbsten.katachi.intellij.presentation.entry.decideNotification
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.ScenarioHarness
import me.tbsten.katachi.intellij.testing.cast
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.patternTemplate
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import me.tbsten.katachi.intellij.ui.KatachiToolWindowContent
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.intui.standalone.theme.IntUiTheme
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

@OptIn(ExperimentalTestApi::class)
abstract class RevealTemplateTestBase {
    internal val dispatcher = ManualDispatcher()

    internal val scope = CoroutineScope(dispatcher + SupervisorJob())

    internal val harness = ScenarioHarness(scope, ioDispatcher = dispatcher)

    internal val arch = harness.arch

    /** Enough rows in groups to run far past a 400dp viewport. */
    internal fun fillers(prefix: String, count: Int): List<TemplateModel> =
        (0 until count).map { patternTemplate("$prefix${it / 6}.Filler$it", "$prefix/$it/\${name}.kt") }

    /** Declared first, so first in the index order, though its title sorts after the other's. */
    internal val anyKotlin = patternTemplate("data.ZAnyKotlin", "data/\${name}.kt")

    internal val repository = patternTemplate("data.ARepository", "data/\${name}Repository.kt")

    /** The two templates that both fit `data/UserRepository.kt`, far down the list. */
    internal val catalog = fillers("g", 36) + anyKotlin + repository + fillers("h", 6)

    internal fun idOf(template: TemplateModel, module: KatachiModule = arch) = TemplateId(module.id, template.template)

    @After
    fun tearDown() = scope.cancel()

    internal fun dispatch(vararg intents: KatachiIntent) {
        intents.forEach(harness.vm::dispatch)
        dispatcher.runAll()
    }

    /** The tool window's content as the factory creates it: the state collected, `Opened` sent. */
    internal fun ComposeUiTest.openToolWindow() {
        setContent {
            IntUiTheme {
                Box(Modifier.requiredSize(300.dp, 400.dp).background(JewelTheme.globalColors.panelBackground)) {
                    val state by harness.vm.state.collectAsState()
                    KatachiToolWindowContent(uiStateOf(state, JapaneseKatachiStrings, ScenarioHarness.NOW), harness.vm::dispatch)
                }
            }
        }
        dispatch(KatachiIntent.Opened)
        waitForIdle()
    }

    /** What [View template] on `file`'s notification reveals: the first match of the index order (decision 9). */
    internal fun viewTemplateTargetOf(file: String): Pair<TemplateId, Int> {
        val index = TemplatePlacementIndex.build(harness.state.snapshots) { it.linkedRootPath }
        val path = ROOT.resolve(file)
        val input = NotificationInput(
            file = path,
            content = FileContentState.HasContent,
            availability = EntryAvailability.Ready,
            matches = index.matchesForFile(path),
            settings = EntrySettings(),
            memory = EditorNotificationMemory.EMPTY,
            ledgerEntry = null,
            commentable = true,
        )
        val matches = decideNotification(input).cast<NotificationDecision.ViewTemplate>().matches
        return matches.first().id to matches.size
    }

    internal fun ComposeUiTest.viewport(): Rect = onNodeWithTag(KatachiTestTags.LIST).fetchSemanticsNode().boundsInRoot

    /** Exactly one highlighted header, [title]'s, inside the viewport and under no module band. */
    internal fun ComposeUiTest.assertHighlightedInView(title: String, bandTitles: List<String> = emptyList()) {
        onAllNodesWithTag(KatachiTestTags.HIGHLIGHTED).assertCountEquals(1)
        val node = onNodeWithTag(KatachiTestTags.HIGHLIGHTED)
        node.assert(hasAnyDescendant(hasText(title)))
        val row = node.fetchSemanticsNode().unclippedBounds()
        val list = viewport()
        assertTrue("the highlighted row $row is not inside the viewport $list", row.top >= list.top && row.bottom <= list.bottom)
        for (band in bandTitles) {
            onAllNodesWithText(band).fetchSemanticsNodes().map { it.unclippedBounds() }.forEach { bounds ->
                val covers = bounds.bottom > row.top && bounds.top < row.bottom
                assertFalse("the module band \"$band\" at $bounds covers the highlighted row $row", covers)
            }
        }
    }

    internal fun ComposeUiTest.isInView(title: String): Boolean {
        val list = viewport()
        return onAllNodesWithText(title).fetchSemanticsNodes().map { it.unclippedBounds() }.any { it.top >= list.top && it.bottom <= list.bottom }
    }

    /** Where the node is, not clipped by the scrolling list as `boundsInRoot` is. */
    internal fun SemanticsNode.unclippedBounds(): Rect = Rect(positionInRoot, size.toSize())
}
