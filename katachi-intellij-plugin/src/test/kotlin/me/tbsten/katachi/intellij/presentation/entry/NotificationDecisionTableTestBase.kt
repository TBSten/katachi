package me.tbsten.katachi.intellij.presentation.entry

import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.notificationInput
import me.tbsten.katachi.intellij.testing.placementMatch
import me.tbsten.katachi.intellij.testing.template
import me.tbsten.katachi.intellij.testing.underRoot

abstract class NotificationDecisionTableTestBase {
    internal val one = placementMatch()

    internal val several = listOf(
        placementMatch(template("data.Repository", id = "impl")),
        placementMatch(template("data.Repository", id = "fake")),
        placementMatch(template("ui.Screen")),
    )

    internal val twoDefinitions = listOf(one, placementMatch(template("data.Repository"), definition = module(":arch-b")))

    internal val ledgerTemplate = TemplateId(module().id, "data.Repository")

    internal val fileA = underRoot("src/A.kt")

    internal val fileB = underRoot("src/B.kt")

    internal val hidden = NotificationDecision.Hidden

    internal fun decide(
        content: FileContentState = FileContentState.Empty,
        matches: List<PlacementMatch> = listOf(one),
        settings: EntrySettings = EntrySettings(),
        memory: EditorNotificationMemory = EditorNotificationMemory.EMPTY,
        ledger: LedgerEntry? = null,
        availability: EntryAvailability = EntryAvailability.Ready,
        commentable: Boolean = true,
        file: java.nio.file.Path = fileA,
    ) = decideNotification(notificationInput(file, content, availability, matches, settings, memory, ledger, commentable))
}
