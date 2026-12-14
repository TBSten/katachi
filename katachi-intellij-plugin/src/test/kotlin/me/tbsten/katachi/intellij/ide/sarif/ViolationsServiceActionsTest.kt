package me.tbsten.katachi.intellij.ide.sarif

import com.intellij.notification.Notification
import com.intellij.notification.Notifications
import com.intellij.openapi.actionSystem.ActionManager
import me.tbsten.katachi.intellij.ide.KatachiBundle
import me.tbsten.katachi.intellij.ide.KatachiNotifications
import me.tbsten.katachi.intellij.ide.PlannedCheck
import me.tbsten.katachi.intellij.model.ViolationsState

/** Running the check from an empty state and over several definition modules, and the registered actions. */
internal class ViolationsServiceActionsTest : ViolationsServiceTestBase() {
    fun `test 何も検出も読み込みもしていない状態から RunCheck を実行しても唯一の定義モジュールの検査を走らせる`() {
        installForActions()
        assertTrue(projectService.viewModel.definitionModules.isEmpty())
        gradle.checks += PlannedCheck(sarif = sarif("src/service/Stray.kt"), fails = true)

        runCheckAction()

        waitUntil("the check ran") { gradle.checkRequests.size == 1 }
        assertEquals(listOf(":arch:test"), gradle.checkRequests.single().taskNames)
        waitViolations("ready") { it is ViolationsState.Ready }
    }

    fun `test 定義モジュールが複数あってもファイルの置き場所から検査する対象を決める`() {
        synced = syncedWithDefinition(":arch", ":arch-b")
        installForActions()
        val file = writeFile("arch-b/src/test/kotlin/Rules.kt", "// rules\n")

        runCheckAction(file)

        waitUntil("the check ran") { gradle.checkRequests.size == 1 }
        assertEquals(listOf(":arch-b:test"), gradle.checkRequests.single().taskNames)
    }

    fun `test 対象を決められなければ balloon で伝え検査は走らせない`() {
        synced = syncedWithDefinition(":arch", ":arch-b")
        val notifications = java.util.Collections.synchronizedList(mutableListOf<Notification>())
        project.messageBus.connect(testRootDisposable).subscribe(
            Notifications.TOPIC,
            object : Notifications {
                override fun notify(notification: Notification) {
                    notifications += notification
                }
            },
        )
        installForActions()

        runCheckAction()

        waitUntil("a balloon") { notifications.any { it.groupId == KatachiNotifications.GROUP_ID } }
        assertEquals(KatachiBundle.message("violations.checkTargetUnknown"), notifications.first { it.groupId == KatachiNotifications.GROUP_ID }.content)
        idle(300)
        assertEquals(0, gradle.checkRequests.size)
    }

    fun `test 2 つのアクションが登録されている`() {
        assertNotNull(ActionManager.getInstance().getAction(RunCheckAction.ID))
        assertNotNull(ActionManager.getInstance().getAction(me.tbsten.katachi.intellij.ide.RefreshDefinitionAction.ID))
    }
}
