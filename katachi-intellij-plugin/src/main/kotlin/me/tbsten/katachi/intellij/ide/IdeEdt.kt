package me.tbsten.katachi.intellij.ide

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.EDT
import com.intellij.openapi.project.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// How the IDE effects reach the EDT: none of them runs for a project that is closing.

/** Runs [block] on the EDT; null when the project is closing. */
internal suspend fun <T> Project.onEdtUnlessDisposed(block: suspend () -> T): T? = withContext(Dispatchers.EDT) {
    if (isDisposed) null else block()
}

/** Runs [block] on the EDT later, through sdkCall; dropped once the project is closing. */
internal fun Project.laterOnEdt(action: String, block: () -> Unit) {
    sdkCall("schedule: $action") {
        ApplicationManager.getApplication().invokeLater({ sdkCall(action, block) }, disposed)
    }
}

/** A warning balloon of katachi's notification group. */
internal fun Project.warnBalloon(text: String) = laterOnEdt("show the balloon \"$text\"") {
    NotificationGroupManager.getInstance().getNotificationGroup(KatachiNotifications.GROUP_ID)
        .createNotification(text, NotificationType.WARNING)
        .notify(this)
}
