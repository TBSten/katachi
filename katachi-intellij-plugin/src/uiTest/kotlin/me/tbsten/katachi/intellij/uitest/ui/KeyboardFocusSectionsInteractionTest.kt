package me.tbsten.katachi.intellij.uitest.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Folding sections and moving across them with the keyboard. */
@OptIn(ExperimentalTestApi::class)
class KeyboardFocusSectionsInteractionTest : KeyboardFocusInteractionTestBase() {
    @Test
    fun `帯の左は畳み、右は開き、既に畳んだ・開いた状態では何も送らない`() = runComposeUiTest {
        val host = Host(loaded())
        show(host)
        onNodeWithTag(bandA).requestFocus()

        var sent = host.sent.size
        press(bandA, Key.DirectionRight)
        assertEquals("開いている帯の → は何もしない", sent, host.sent.size)
        press(bandA, Key.DirectionLeft)
        assertTrue(archA.id in host.state.view.collapsedModules)
        sent = host.sent.size
        press(bandA, Key.DirectionLeft)
        assertEquals("畳んだ帯の ← は何もしない", sent, host.sent.size)
        press(bandA, Key.DirectionRight)
        assertTrue(archA.id !in host.state.view.collapsedModules)
    }

    @Test
    fun `畳んだ帯の下は次の帯へ移る`() = runComposeUiTest {
        val host = Host(loaded())
        show(host)
        onNodeWithTag(bandA).requestFocus()
        press(bandA, Key.DirectionLeft)

        press(bandA, Key.DirectionDown)
        onNodeWithTag(bandB).assertIsFocused()
    }
}
