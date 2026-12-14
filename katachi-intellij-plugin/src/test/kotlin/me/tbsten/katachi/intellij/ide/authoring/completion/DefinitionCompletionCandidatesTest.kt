package me.tbsten.katachi.intellij.ide.authoring.completion

import com.intellij.testFramework.DumbModeTestUtils
import me.tbsten.katachi.intellij.ide.definition.ResolvedSite
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DefinitionState
import me.tbsten.katachi.intellij.model.Freshness

/** Which candidates completion offers, before the definition is read and during indexing, and in what order. */
internal class DefinitionCompletionCandidatesTest : DefinitionCompletionTestBase() {
    fun `test 定義がまだ読まれていなければ何も出さず 読み込みを1度頼む`() {
        service.emit(DefinitionState.NotLoaded)
        open(
            """
            "*Screen.kt".file().template {
                captureValue("<caret>")
            }
            """,
        )

        assertEquals(emptyList<String>(), offered())
        assertTrue(service.ensureLoadedCalls >= 1)
    }

    fun `test indexing 中でも候補が出る`() {
        open(
            """
            "*Screen.kt".file().template {
                captureValue("<caret>")
            }
            """,
        )

        val names = DumbModeTestUtils.computeInDumbModeSynchronously(project) { offered() }

        assertEquals(listOf("feature", "name", "nameOf"), names)
    }

    fun `test 引数の arg の候補は group を省いた指定でも出る`() {
        open(
            """
            "NewFeature".templateSet {
                template("FeatureViewModel") { arg("<caret>", "x") }
            }
            """,
        )
        assertEquals(listOf("feature", "layer", "title", "withState"), offered().sorted())

        open(
            """
            "NewFeature".templateSet {
                template("Screen") { arg("<caret>", "x") }
            }
            """,
        )
        assertEquals(listOf("feature", "name", "nameOf", "title", "withState"), offered().sorted())

        // Two templates of the role: the role alone says nothing, with the id it does.
        open(
            """
            "NewFeature".templateSet {
                template("Repository") { arg("<caret>", "x") }
            }
            """,
        )
        assertEquals(emptyList<String>(), offered().filter { it in REPOSITORY_ONLY })
        open(
            """
            "NewFeature".templateSet {
                template("Repository.b") { arg("<caret>", "x") }
            }
            """,
        )
        assertEquals(listOf("bOnly", "title"), offered().sorted())
    }

    fun `test 組の指定は template の候補にも arg の候補にも出ない`() {
        open(
            """
            "NewFeature".templateSet {
                template("<caret>")
            }
            """,
        )
        assertTrue(offered().none { it.contains("NewFeature") })

        open(
            """
            "NewFeature".templateSet {
                template("feature.NewFeature") { arg("<caret>", "x") }
            }
            """,
        )
        assertEquals(emptyList<String>(), offered().filter { it == "setParameter" })
    }

    fun `test 最も近い行の template を選び capture の tail にそのテンプレートの指定が出る`() {
        // The definition says lines 2 (screen), 6 (data.Repository.a) and 10 (data.Repository.b); the file is now 1 and 2 lines further down.
        service.emit(
            DefinitionState.Ready(
                listOf(AuthoringFixtures.snapshotWithSites(AuthoringFixtures.screen to 2, AuthoringFixtures.repositoryA to 6, AuthoringFixtures.repositoryB to 10)),
                Freshness.Fresh,
            ),
        )
        val blank = "\n".repeat(4)
        open(
            """
            "a".file().template { }$blank
            "b".file().template {
                captureValue("<caret>")
            }
            """,
        )
        for (line in listOf(2, 6, 10)) {
            service.resolveWith(DeclarationSiteRef("ScreenRole.kt", line), ResolvedSite.Found(myFixture.file.virtualFile, line))
        }

        myFixture.completeBasic()
        val shown = shownItems()

        assertEquals(setOf("aOnly"), shown.keys - "ScreenRole.kt")
        assertEquals("path capture" to " (data.Repository.a)", shown["aOnly"])

        val blankMore = "\n".repeat(9)
        open(
            """
            "a".file().template { }$blankMore
            "b".file().template {
                captureValue("<caret>")
            }
            """,
        )
        myFixture.completeBasic()
        val second = shownItems()

        assertEquals(setOf("bOnly"), second.keys - "ScreenRole.kt")
        assertEquals("path capture" to " (data.Repository.b)", second["bOnly"])
    }

    fun `test 候補は Kotlin やプラットフォームの候補より上に並び 後者も消えない`() {
        myFixture.addFileToProject("Other.kt", "")
        myFixture.addFileToProject("Another.kt", "")
        open(
            """
            "*Screen.kt".file().template {
                captureValue("<caret>")
            }
            """,
        )

        myFixture.completeBasic()
        val all = myFixture.lookupElementStrings.orEmpty()

        assertEquals(listOf("feature", "name", "nameOf"), all.take(3))
        assertTrue("the platform's own candidates stay: $all", "ScreenRole.kt" in all)
    }
}
