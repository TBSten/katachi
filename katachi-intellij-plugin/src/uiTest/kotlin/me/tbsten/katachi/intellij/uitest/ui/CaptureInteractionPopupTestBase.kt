package me.tbsten.katachi.intellij.uitest.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import me.tbsten.katachi.intellij.model.DescriptionSnapshot
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.presentation.CandidateList
import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.presentation.JapaneseKatachiStrings
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.KatachiScreenState
import me.tbsten.katachi.intellij.presentation.ScreenPhase
import me.tbsten.katachi.intellij.presentation.applyFormIntent
import me.tbsten.katachi.intellij.presentation.uiStateOf
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.ScenarioHarness
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import me.tbsten.katachi.intellij.ui.KatachiToolWindowContent
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.intui.standalone.theme.IntUiTheme

@OptIn(ExperimentalTestApi::class)
abstract class CaptureInteractionPopupTestBase {
    internal val arch = module(":arch-a")

    internal val viewModel = TemplateId(arch.id, "feature.ViewModel")

    internal val feature = FieldId(viewModel, "feature")

    internal val name = FieldId(viewModel, "name")

    internal val featureTag = KatachiTestTags.field(feature)

    internal class Host(initial: KatachiScreenState) {
        var state by mutableStateOf(initial)
        val sent = mutableListOf<KatachiIntent>()

        fun send(intent: KatachiIntent) {
            sent += intent
            applyFormIntent(state, intent)?.let { state = it }
        }

        val generated: Boolean get() = sent.any { it == KatachiIntent.Generate }
    }

    internal fun loaded(candidates: CandidateList = CandidateList(listOf("home", "settings", "profile"), directoryPattern = "feature/{value}")) =
        KatachiScreenState(
            phase = ScreenPhase.Ready,
            modules = listOf(arch),
            snapshots = listOf(DescriptionSnapshot(arch, "0.3.0", ContractFixtures.templates("capture"), ScenarioHarness.NOW)),
            captureCandidates = mapOf(feature to candidates),
        )

    internal fun ComposeUiTest.show(host: Host) {
        setContent {
            IntUiTheme {
                Box(Modifier.requiredSize(420.dp, 720.dp).background(JewelTheme.globalColors.panelBackground)) {
                    KatachiToolWindowContent(uiStateOf(host.state, JapaneseKatachiStrings, ScenarioHarness.NOW), host::send)
                }
            }
        }
    }

    /** The form of the template open, `name` filled so that only `feature` stands between the user and Generate. */
    internal fun ComposeUiTest.openForm(host: Host) {
        show(host)
        onNodeWithTag(KatachiTestTags.check(viewModel)).performClick()
        waitForIdle()
        inputOf(KatachiTestTags.field(name)).performTextInput("User")
        waitForIdle()
    }

    internal fun ComposeUiTest.press(tag: String, key: Key) {
        inputOf(tag).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    internal fun ComposeUiTest.candidateShown(value: String): Boolean =
        onAllNodes(hasTestTag(KatachiTestTags.candidate(feature, value))).fetchSemanticsNodes().isNotEmpty()
}
