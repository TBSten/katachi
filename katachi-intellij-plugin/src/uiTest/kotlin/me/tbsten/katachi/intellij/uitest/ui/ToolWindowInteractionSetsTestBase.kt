package me.tbsten.katachi.intellij.uitest.ui

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.presentation.BodyUi
import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.presentation.JapaneseKatachiStrings
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.ListItemUi
import me.tbsten.katachi.intellij.presentation.uiStateOf
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.ScenarioHarness
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import me.tbsten.katachi.intellij.ui.KatachiToolWindowContent
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.intui.standalone.theme.IntUiTheme
import org.junit.After

@OptIn(ExperimentalTestApi::class)
abstract class ToolWindowInteractionSetsTestBase {
    internal val dispatcher = ManualDispatcher()

    internal val scope = CoroutineScope(dispatcher + SupervisorJob())

    internal val harness = ScenarioHarness(scope, ioDispatcher = dispatcher).also { it.loadJson = ContractFixtures.json("synthetic-template-set") }

    internal val arch = harness.arch

    internal fun idOf(template: String) = TemplateId(arch.id, template)

    internal val starter = idOf("Starter")

    internal val newFeature = idOf("feature.NewFeature")

    internal val broken = idOf("feature.Broken")

    internal val screen = idOf("feature.FeatureScreen")

    internal val viewModel = idOf("feature.FeatureViewModel")

    internal val logger = idOf("shared.Logger")

    @After
    fun tearDown() = scope.cancel()

    /** Lets the composition and the ViewModel's coroutines (parked on the manual dispatcher) run until neither has more to do. */
    internal fun ComposeUiTest.settle() {
        repeat(3) {
            waitForIdle()
            dispatcher.runAll()
        }
        waitForIdle()
    }

    internal fun ComposeUiTest.openToolWindow() {
        setContent {
            IntUiTheme {
                Box(Modifier.requiredSize(420.dp, 740.dp).background(JewelTheme.globalColors.panelBackground)) {
                    val state by harness.vm.state.collectAsState()
                    KatachiToolWindowContent(uiStateOf(state, JapaneseKatachiStrings, ScenarioHarness.NOW), harness.vm::dispatch)
                }
            }
        }
        harness.vm.dispatch(KatachiIntent.Opened)
        settle()
    }

    internal fun ComposeUiTest.check(id: TemplateId) {
        onNodeWithTag(KatachiTestTags.check(id)).performClick()
        settle()
    }

    internal fun ComposeUiTest.type(id: TemplateId, parameter: String, text: String) {
        inputOf(KatachiTestTags.field(FieldId(id, parameter))).performTextInput(text)
        settle()
    }

    internal fun ComposeUiTest.fieldShown(id: TemplateId, parameter: String): Boolean =
        onAllNodes(hasTestTag(KatachiTestTags.field(FieldId(id, parameter)))).fetchSemanticsNodes().isNotEmpty()

    internal fun ComposeUiTest.generate() {
        onNodeWithTag(KatachiTestTags.GENERATE).assertIsEnabled().performClick()
        settle()
    }

    internal fun shownRowIds(): List<TemplateId> =
        ((uiStateOf(harness.state, JapaneseKatachiStrings, ScenarioHarness.NOW).body as BodyUi.Listing).list.items)
            .mapNotNull { (it as? ListItemUi.Row)?.row?.id }
}

internal fun SemanticsNodeInteraction.toolWindowInteractionSetsTestAssertEditableTextIs(expected: String) =
    assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(expected)))
