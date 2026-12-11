@file:OptIn(ExperimentalTestApi::class)

package me.tbsten.katachi.intellij.uitest.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import me.tbsten.katachi.intellij.data.placement.DirectoryLister
import me.tbsten.katachi.intellij.model.DescriptionSnapshot
import me.tbsten.katachi.intellij.model.ModuleTemplate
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
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.file
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.stringParam
import me.tbsten.katachi.intellij.testing.template
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import me.tbsten.katachi.intellij.ui.KatachiToolWindowContent
import me.tbsten.katachi.intellij.ui.dialog.GenerateDialogContent
import me.tbsten.katachi.intellij.uitest.dialog.DialogHost
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.intui.standalone.theme.IntUiTheme
import kotlin.random.Random

// What CandidatePopupPropertyTest plays: the keys and clicks of a sequence, and the two screens it plays them on.

/** The capture field's candidates the popup offers, on both surfaces. */
internal val POPUP_CANDIDATES = listOf("home", "settings", "profile")

internal sealed interface CandidatePopupOp {
    data object Down : CandidatePopupOp
    data object Chevron : CandidatePopupOp
    data object Up : CandidatePopupOp
    data object Enter : CandidatePopupOp
    data object CmdEnter : CandidatePopupOp
    data object Esc : CandidatePopupOp
    data class Type(val text: String) : CandidatePopupOp
    data class Click(val index: Int) : CandidatePopupOp
}

internal val POPUP_TYPED = listOf("", "h", "ho", "SE", "zzz", "home", "Pro")

internal fun popupOpsOf(random: Random, length: Int): List<CandidatePopupOp> = List(length) {
    when (random.nextInt(17)) {
        in 0..3 -> CandidatePopupOp.Down
        in 4..5 -> CandidatePopupOp.Chevron
        6 -> CandidatePopupOp.Up
        in 7..8 -> CandidatePopupOp.Enter
        9 -> CandidatePopupOp.CmdEnter
        in 10..11 -> CandidatePopupOp.Esc
        in 12..13 -> CandidatePopupOp.Type(POPUP_TYPED[random.nextInt(POPUP_TYPED.size)])
        else -> CandidatePopupOp.Click(random.nextInt(3))
    }
}

/** One screen the sequence is played on. */
internal interface PopupSurface {
    val fieldTag: String

    /** The candidates in the order the popup lists them (the dialog reads them from the disk, which sorts them). */
    val listed: List<String>

    /** The test tag of the candidate [value] row of the popup. */
    fun candidateTag(value: String): String

    fun ComposeUiTest.show()
    fun value(): String

    /** Everything that reached the screen's owner (intents, calls): Esc and Enter of an open popup must not add to it. */
    fun told(): Int

    /** Generate requests so far. */
    fun generated(): Int

    /** Times the screen asked to be left (the dialog's cancel); the tool window has none. */
    fun left(): Int

    /** The inputs told for the field, in order, when the surface records them. */
    fun inputs(): List<String>?
}

internal class ToolWindowPopupSurface : PopupSurface {
    private val arch = module(":arch-a")
    private val viewModel = TemplateId(arch.id, "feature.ViewModel")
    private val feature = FieldId(viewModel, "feature")
    private var state by mutableStateOf(
        KatachiScreenState(
            phase = ScreenPhase.Ready,
            modules = listOf(arch),
            snapshots = listOf(DescriptionSnapshot(arch, "0.3.0", ContractFixtures.templates("capture"), ScenarioHarness.NOW)),
            captureCandidates = mapOf(feature to CandidateList(POPUP_CANDIDATES, directoryPattern = "feature/{value}")),
        ),
    )
    private val sent = mutableListOf<KatachiIntent>()
    override val fieldTag = KatachiTestTags.field(feature)
    override val listed = POPUP_CANDIDATES
    override fun candidateTag(value: String) = KatachiTestTags.candidate(feature, value)

    override fun ComposeUiTest.show() {
        setContent {
            IntUiTheme {
                Box(Modifier.requiredSize(420.dp, 720.dp).background(JewelTheme.globalColors.panelBackground)) {
                    KatachiToolWindowContent(uiStateOf(state, JapaneseKatachiStrings, ScenarioHarness.NOW), ::send)
                }
            }
        }
        onNodeWithTag(KatachiTestTags.check(viewModel)).performClick()
        waitForIdle()
        inputOf(KatachiTestTags.field(FieldId(viewModel, "name"))).performTextInput("User")
        waitForIdle()
    }

    private fun send(intent: KatachiIntent) {
        sent += intent
        applyFormIntent(state, intent)?.let { state = it }
    }

    override fun value() = state.form.inputOf(feature).orEmpty()
    override fun told() = sent.size
    override fun generated() = sent.count { it == KatachiIntent.Generate }
    override fun left() = 0
    override fun inputs() = sent.filterIsInstance<KatachiIntent.Input>().filter { it.field == feature }.map { it.value }
}

internal class DialogPopupSurface : PopupSurface {
    private val screen = ModuleTemplate(
        module(":arch-a"),
        template(
            "ui.Screen",
            parameters = listOf(stringParam("name")),
            files = listOf(file("x.kt", path = null, pattern = "feature/\${feature}/\${name}Screen.kt")),
            captures = listOf(capture("feature")),
        ),
    )
    private val host = DialogHost(listOf(screen), lister = DirectoryLister { POPUP_CANDIDATES })
    override val fieldTag = KatachiTestTags.field(FieldId(screen.id, "feature"))
    override val listed = POPUP_CANDIDATES.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it })
    override fun candidateTag(value: String) = KatachiTestTags.candidate(FieldId(screen.id, "feature"), value)

    override fun ComposeUiTest.show() {
        setContent {
            IntUiTheme {
                Box(Modifier.requiredSize(520.dp, 640.dp).background(JewelTheme.globalColors.panelBackground)) {
                    GenerateDialogContent(host.ui, host.strings, host.actions)
                }
            }
        }
        host.settle()
        waitForIdle()
        inputOf(KatachiTestTags.field(FieldId(screen.id, "name"))).performTextInput("User")
        host.settle()
        waitForIdle()
    }

    override fun value() = host.viewModel.state.value.fields.first { it.name == "feature" }.value.orEmpty()
    override fun told() = host.calls.size
    override fun generated() = host.generated.size
    override fun left() = host.cancelled
    override fun inputs() = host.calls.filter { it.startsWith("input:feature=") }.map { it.removePrefix("input:feature=") }
}
