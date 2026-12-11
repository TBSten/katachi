package me.tbsten.katachi.intellij.uitest.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import me.tbsten.katachi.intellij.testing.capture
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The candidate popup of a capture field, played as a sequence of the keys and clicks a user makes (ide-review-screens plan 4.2,
 * the operations OpenCandidates / PickCandidate / PressEscape and invariants 2, 4 and 5), in the tool window and in the
 * dialog, through the real Composables. After every step:
 *
 * - (4) Esc with the popup open closes only the popup: nothing else is told (no intent, no cancel) and the field keeps the focus.
 * - (5) Enter and Cmd+Enter with the popup open generate nothing, and leave it closed.
 * - (2) A candidate taken (Enter on the highlighted one, or a click) is the field's value, told as the same input typing it would tell.
 *
 * Sequences are drawn from `-Pkatachi.pbt.seed` (shorter than the screen machines': each step drives a real popup). A failure
 * prints the shortest sequence found by dropping steps one at a time.
 */
@OptIn(ExperimentalTestApi::class)
class CandidatePopupPropertyTest {
    private val seed = System.getProperty("katachi.pbt.seed")?.toLong() ?: 20261018L
    private val scale = System.getProperty("katachi.pbt.scale")?.toDouble() ?: 1.0

    /** What the steps reached, so that the checks are known to have been put to the test. */
    private val reached = sortedMapOf<String, Int>()

    private fun reach(key: String) {
        reached.merge(key, 1, Int::plus)
    }

    private fun ComposeUiTest.isOpen(surface: PopupSurface): Boolean =
        POPUP_CANDIDATES.any { onAllNodes(hasTestTag(surface.candidateTag(it))).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.press(surface: PopupSurface, key: Key, command: Boolean = false) {
        inputOf(surface.fieldTag).performKeyInput {
            if (command) keyDown(Key.MetaLeft)
            pressKey(key)
            if (command) keyUp(Key.MetaLeft)
        }
        waitForIdle()
    }

    /** What the popup lists for the text now typed: the candidates it is a prefix of. */
    private fun shownFor(surface: PopupSurface, text: String) = surface.listed.filter { it.startsWith(text, ignoreCase = true) }

    /** The row an open popup starts on for [text]: the candidate that is the text, else the first; none when it lists nothing. */
    private fun startOf(text: String, surface: PopupSurface): Int {
        val shown = shownFor(surface, text)
        return if (shown.isEmpty()) -1 else shown.indexOf(text).coerceAtLeast(0)
    }

    /** Plays [ops] on a fresh [surface]; returns what the first broken invariant says, or `null`. */
    private fun play(make: () -> PopupSurface, ops: List<CandidatePopupOp>): String? {
        var problem: String? = null
        runComposeUiTest {
            val surface = make()
            with(surface) { show() }
            inputOf(surface.fieldTag).requestFocus()
            waitForIdle()
            // The highlighted row of the open popup, as the keys moved it (-1: none); the popup resets it when what it lists changes.
            var highlighted = -1
            for ((step, op) in ops.withIndex()) {
                val openBefore = isOpen(surface)
                val told = surface.told()
                val generated = surface.generated()
                val left = surface.left()
                val valueBefore = surface.value()
                val shown = shownFor(surface, valueBefore)
                val inputsBefore = surface.inputs()
                val label = "step ${step + 1} $op (popup ${if (openBefore) "open" else "closed"}, highlighted $highlighted, text '$valueBefore')"
                when (op) {
                    CandidatePopupOp.Down -> press(surface, Key.DirectionDown)
                    CandidatePopupOp.Chevron -> {
                        clickChevron(surface.fieldTag)
                        waitForIdle()
                    }
                    CandidatePopupOp.Up -> press(surface, Key.DirectionUp)
                    CandidatePopupOp.Enter -> press(surface, Key.Enter)
                    CandidatePopupOp.CmdEnter -> press(surface, Key.Enter, command = true)
                    CandidatePopupOp.Esc -> press(surface, Key.Escape)
                    is CandidatePopupOp.Type -> {
                        inputOf(surface.fieldTag).performTextReplacement(op.text)
                        waitForIdle()
                    }
                    is CandidatePopupOp.Click -> if (openBefore) {
                        shown.getOrNull(op.index % shown.size.coerceAtLeast(1))?.let {
                            onNodeWithTag(surface.candidateTag(it)).performClick()
                            waitForIdle()
                        }
                    }
                }
                val openAfter = isOpen(surface)
                if (openBefore) reach("${op::class.simpleName} with the popup open")
                if (openBefore && op == CandidatePopupOp.Enter && highlighted >= 0) reach("Enter took a highlighted candidate")
                if (!openBefore && openAfter) reach(if (op == CandidatePopupOp.Chevron) "popup opened by the chevron" else "popup opened")
                if (openBefore && (op == CandidatePopupOp.Esc)) {
                    if (openAfter) problem = "$label: Esc left the popup open"
                    else if (surface.told() != told || surface.left() != left) problem = "$label: Esc of an open popup told the screen something (${surface.told() - told} calls, cancelled ${surface.left() - left})"
                    else runCatching { inputOf(surface.fieldTag).assertIsFocused() }.exceptionOrNull()
                        ?.let { problem = "$label: the field lost the focus: ${it.message}" }
                }
                if (problem == null && openBefore && (op == CandidatePopupOp.Enter || op == CandidatePopupOp.CmdEnter)) {
                    if (surface.generated() != generated) problem = "$label: generated with the popup open"
                    else if (openAfter) problem = "$label: the popup is still open"
                    else if (op == CandidatePopupOp.Enter && highlighted >= 0) {
                        val taken = shown.getOrNull(highlighted)
                        val inputs = surface.inputs()
                        if (surface.value() != taken) problem = "$label: took '${surface.value()}', not the highlighted $taken"
                        else if (taken != valueBefore && inputs != null && inputs.lastOrNull() != taken) {
                            problem = "$label: told ${inputs.drop(inputsBefore?.size ?: 0)}, not the input '$taken' typing it would tell"
                        }
                    } else if (op == CandidatePopupOp.Enter) {
                        // Nothing highlighted: Enter takes nothing, tells nothing and only closes the popup.
                        if (surface.value() != valueBefore) problem = "$label: nothing was highlighted and Enter changed the text to '${surface.value()}'"
                        else if (surface.inputs() != inputsBefore) problem = "$label: nothing was highlighted and Enter told ${surface.inputs()?.drop(inputsBefore?.size ?: 0)}"
                    }
                }
                if (problem == null && op is CandidatePopupOp.Click && openBefore && shown.isNotEmpty()) {
                    val picked = shown[op.index % shown.size]
                    val inputs = surface.inputs()
                    if (surface.value() != picked) problem = "$label: clicked '$picked' and the field holds '${surface.value()}'"
                    else if (openAfter) problem = "$label: the popup is still open after a click"
                    else if (inputs != null && inputs.lastOrNull() != picked) problem = "$label: told ${inputs.drop(inputsBefore?.size ?: 0)}, not the input '$picked' typing it would tell"
                }
                if (problem != null) break
                highlighted = when {
                    !openAfter -> -1
                    // An open popup starts on the candidate the text is, else on the first; what it lists changing starts it again.
                    !openBefore -> startOf(surface.value(), surface)
                    op is CandidatePopupOp.Type -> if (surface.value() == valueBefore) highlighted else startOf(surface.value(), surface)
                    op == CandidatePopupOp.Down -> (highlighted + 1).coerceAtMost(shownFor(surface, surface.value()).lastIndex)
                    op == CandidatePopupOp.Up -> (highlighted - 1).coerceAtLeast(0)
                    else -> highlighted
                }
            }
        }
        return problem
    }

    private fun check(name: String, make: () -> PopupSurface, sequences: Int, length: Int) {
        val random = Random(seed)
        repeat((sequences * scale).toInt().coerceAtLeast(1)) {
            val ops = popupOpsOf(random, length)
            val first = play(make, ops) ?: return@repeat
            // Drop one step at a time while it still fails.
            var shortest = ops
            var message = first
            var shrunk = true
            while (shrunk && shortest.size > 1) {
                shrunk = false
                for (index in shortest.indices) {
                    val candidate = shortest.filterIndexed { i, _ -> i != index }
                    val failure = play(make, candidate) ?: continue
                    shortest = candidate
                    message = failure
                    shrunk = true
                    break
                }
            }
            throw AssertionError("$name (seed $seed): $message\n  ops: $shortest")
        }
        println("[pbt] candidate popup $name: reached=$reached (seed=$seed)")
        for (key in listOf("Esc with the popup open", "Enter with the popup open", "CmdEnter with the popup open", "Click with the popup open", "Enter took a highlighted candidate", "popup opened", "popup opened by the chevron")) {
            assertTrue("$name never reached '$key': $reached", (reached[key] ?: 0) > 0)
        }
    }

    @Test
    fun `ツールウィンドウでどんなキーとクリックの列でも開いているEscは閉じるだけで開いているEnterは生成せず選んだ候補が値になる`() {
        check("tool window", { ToolWindowPopupSurface() }, sequences = 14, length = 10)
    }

    @Test
    fun `ダイアログでどんなキーとクリックの列でも開いているEscは閉じるだけで開いているEnterは生成せず選んだ候補が値になる`() {
        check("dialog", { DialogPopupSurface() }, sequences = 14, length = 10)
    }
}
