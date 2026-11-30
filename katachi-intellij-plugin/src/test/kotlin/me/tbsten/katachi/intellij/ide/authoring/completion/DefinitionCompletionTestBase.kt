package me.tbsten.katachi.intellij.ide.authoring.completion

import com.intellij.testFramework.replaceService
import me.tbsten.katachi.intellij.AnalysisTestBase
import me.tbsten.katachi.intellij.ide.authoring.AuthoringPorts
import me.tbsten.katachi.intellij.ide.definition.FakeDefinitionModelService
import me.tbsten.katachi.intellij.ide.definition.ResolvedSite
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DefinitionState
import me.tbsten.katachi.intellij.model.Freshness

internal abstract class DefinitionCompletionTestBase : AnalysisTestBase() {
    internal lateinit var service: FakeDefinitionModelService

    override fun setUp() {
        super.setUp()
        service = FakeDefinitionModelService()
        project.replaceService(AuthoringPorts::class.java, AuthoringPorts { service }, testRootDisposable)
        service.emit(DefinitionState.Ready(listOf(AuthoringFixtures.snapshotWithSiteAt(2)), Freshness.Fresh))
    }

    /**
     * Opens `ScreenRole.kt` with [text] inside a function (a definition's statements are not top level), so that the first
     * line of [text] is line 2, and lets the fake resolver say that the site on line 2 is in this file.
     */
    internal fun open(text: String) {
        myFixture.configureByText("ScreenRole.kt", AuthoringFixtures.inFunction(text.trimIndent()))
        service.resolveWith(DeclarationSiteRef("ScreenRole.kt", 2), ResolvedSite.Found(myFixture.file.virtualFile, 2))
    }

    /** What completing offers, without the open file's own name, which the platform's file references add inside any path-like string. */
    internal fun offered(): List<String> {
        myFixture.completeBasic()
        return myFixture.lookupElementStrings.orEmpty().filter { it != "ScreenRole.kt" }
    }

    /** The type text and the tail text of each item the popup shows, by lookup string. */
    internal fun shownItems(): Map<String, Pair<String?, String?>> = myFixture.lookup.items.associate { item ->
        val presentation = com.intellij.codeInsight.lookup.LookupElementPresentation()
        item.renderElement(presentation)
        item.lookupString to (presentation.typeText to presentation.tailText)
    }

    internal companion object {
        val CAPTURES = setOf("feature", "name", "nameOf")
        val REPOSITORY_ONLY = setOf("aOnly", "bOnly")
        val ARG_NAMES = setOf("feature", "layer", "name", "nameOf", "title", "withState")
    }
}
