package me.tbsten.katachi.intellij.ide.newmenu

import com.intellij.ide.IdeView
import com.intellij.openapi.actionSystem.ActionGroup
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.psi.PsiDirectory

internal abstract class NewMenuTestSupport : NewMenuTestBase() {
    internal val example get() = "feature/src/main/com/example"

    internal fun brokenView(failure: Throwable): IdeView = object : IdeView {
        override fun getDirectories(): Array<PsiDirectory> = throw failure
        override fun getOrChooseDirectory(): PsiDirectory? = null
    }

    internal fun leavesOf(actions: Array<AnAction>): List<AnAction> =
        actions.flatMap { if (it is ActionGroup) leavesOf(it.getChildren(null)) else listOf(it) }
}
