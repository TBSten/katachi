package me.tbsten.katachi.intellij.uitest.dialog

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import me.tbsten.katachi.intellij.model.ModuleTemplate
import me.tbsten.katachi.intellij.testing.booleanParam
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.enumParam
import me.tbsten.katachi.intellij.testing.file
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.stringParam
import me.tbsten.katachi.intellij.testing.template
import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.ui.KatachiTestTags
import me.tbsten.katachi.intellij.ui.dialog.GenerateDialogContent
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.intui.standalone.theme.IntUiTheme

@OptIn(ExperimentalTestApi::class)
abstract class DialogInteractionTestBase {
    internal val archA = module(":arch-a")

    internal val archB = module(":arch-b")

    internal val screen = ModuleTemplate(
        archA,
        template(
            "ui.Screen",
            parameters = listOf(stringParam("name"), booleanParam("preview", "true"), enumParam("scope", listOf("Screen", "App"), default = null), stringParam("entity")),
            files = listOf(file("x.kt", path = null, pattern = "feature/\${feature}/ui/\${name}Screen.kt")),
            captures = listOf(capture("feature")),
        ),
    )

    internal val repository = ModuleTemplate(
        archA,
        template("data.Repository", parameters = listOf(stringParam("entity")), files = listOf(file("x.kt", path = null, pattern = "data/\${name}Repository.kt")), captures = listOf(capture("name"))),
    )

    internal val empty = ModuleTemplate(archA, template("misc.Marker", parameters = emptyList(), files = listOf(file("x.kt", path = null, pattern = "Marker.kt"))))

    internal val many = ModuleTemplate(
        archA,
        template("misc.Wide", parameters = (1..8).map { stringParam("field$it") }, files = listOf(file("x.kt", path = null, pattern = "Wide.kt"))),
    )

    internal val otherScreen = ModuleTemplate(archB, template("ui.Screen", parameters = listOf(stringParam("title")), files = listOf(file("x.kt", path = null, pattern = "app/Screen.kt"))))

    internal fun field(model: ModuleTemplate, name: String) = KatachiTestTags.field(FieldId(model.id, name))

    internal fun ComposeUiTest.show(host: DialogHost, width: Int = 520, height: Int = 640) {
        setContent {
            IntUiTheme {
                Box(Modifier.requiredSize(width.dp, height.dp).background(JewelTheme.globalColors.panelBackground)) {
                    GenerateDialogContent(host.ui, host.strings, host.actions)
                }
            }
        }
        waitForIdle()
    }

    /**
     * Opens the select box tagged [tag] and picks the item with [text] in its popup. The click that
     * follows a pick in the same box does not open the popup (the box is focused and the first press is
     * taken by Jewel), so a second click is made when no popup came up.
     */
    internal fun ComposeUiTest.pick(tag: String, text: String) {
        val popup = hasTestTag("Jewel.ComboBox.Popup")
        onNodeWithTag(tag).performClick()
        waitForIdle()
        if (onAllNodes(popup, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            onNodeWithTag(tag).performClick()
            waitForIdle()
        }
        onNode(hasText(text) and hasAnyAncestor(hasTestTag("Jewel.ComboBox.Popup")), useUnmergedTree = true).performClick()
        waitForIdle()
    }

    internal fun ComposeUiTest.pathText(): String =
        onNodeWithTag(KatachiTestTags.DIALOG_TARGET_PATH).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    internal fun ComposeUiTest.press(tag: String, key: Key) {
        onNodeWithTag(tag).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    internal fun DialogHost.valueOf(name: String): String? = viewModel.state.value.fields.first { it.name == name }.value
}

internal fun androidx.compose.ui.test.SemanticsNodeInteraction.assertEditableTextIs(expected: String) =
    assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(expected)))
