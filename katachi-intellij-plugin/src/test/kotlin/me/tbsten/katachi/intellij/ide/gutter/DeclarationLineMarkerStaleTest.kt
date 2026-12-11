package me.tbsten.katachi.intellij.ide.gutter

import com.intellij.lang.injection.InjectedLanguageManager
import com.intellij.openapi.project.DumbService
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.DumbModeTestUtils
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DefinitionState
import me.tbsten.katachi.intellij.model.DefinitionUnavailableReason
import me.tbsten.katachi.intellij.model.Freshness
import me.tbsten.katachi.intellij.model.MatchOutcome
import me.tbsten.katachi.intellij.model.RuleRef
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.model.StaleReason
import me.tbsten.katachi.intellij.testing.DEFINITION_INSTANT
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.fileDeclarations
import me.tbsten.katachi.intellij.testing.fileRoles
import me.tbsten.katachi.intellij.testing.roleFileDeclarations
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.attribute.FileTime
import java.time.Instant
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

/** Declaration markers for unmatched files and old definitions, and the text of their tooltips. */
internal class DeclarationLineMarkerStaleTest : DeclarationLineMarkerTestBase() {
    fun `test 当たらないファイル 答えの無いファイル katachi の無いプロジェクトには何も出さない`() {
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, outcome = MatchOutcome.Unexpected), allowedService())
        assertEquals(emptyList<DrawnMark>(), drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT))

        ready(serviceFile, null)
        assertEquals(emptyList<DrawnMark>(), redrawn())

        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        hasDefinitionModule = false
        assertEquals(emptyList<DrawnMark>(), redrawn())
    }

    fun `test 定義が古いと許可元に stale を付けて出し続ける`() {
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService(), Freshness.Stale(DEFINITION_INSTANT, StaleReason.DefinitionChanged))
        assertEquals(
            listOf("katachi: domain.Service — allowed by class HealthService (ServiceRole.kt:80) (stale)"),
            drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT).map { it.tooltip },
        )
    }

    fun `test ファイルが定義より後に書かれたか 保存していない編集があると stale 保存しても更新するまで消えない`() {
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        modifiedAt = DEFINITION_INSTANT.plusSeconds(1)
        assertTrue(drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT).single().tooltip!!.endsWith("(stale)"))

        modifiedAt = DEFINITION_INSTANT.minusSeconds(1)
        assertFalse(redrawn().single().tooltip!!.endsWith("(stale)"))

        // From here the world keeps the file's time: a save writes it after the definition was made.
        modifiedAt = null
        assertFalse(redrawn().single().tooltip!!.endsWith("(stale)"))
        typeAtStart("\n\n\n")
        val edited = redrawn().single()
        assertEquals("the ◆ follows its declaration down, before any refresh", 10 to "HealthService", edited.line to edited.leaf)
        assertTrue(edited.tooltip!!.endsWith("(stale)"))

        saveAll()
        assertTrue("saving writes the file after the definition: still stale", redrawn().single().tooltip!!.endsWith("(stale)"))

        refreshedSnapshot()
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        assertFalse("a refresh makes a definition written after the file", redrawn().single().tooltip!!.endsWith("(stale)"))
    }

    fun `test 本物の fileStateOf は VFS の時刻を読み 定義より後に書かれたファイルを stale にする`() {
        useLocalFiles()
        realFileState = true
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        open(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)
        val onDisk = lightPath(serviceFile)
        val file = myFixture.file.virtualFile

        fun writtenAt(time: Instant) {
            Files.setLastModifiedTime(onDisk, FileTime.from(time))
            file.refresh(false, false)
        }

        writtenAt(DEFINITION_INSTANT.minusSeconds(60))
        assertFalse("written before the definition", redrawn().single().tooltip!!.endsWith("(stale)"))
        writtenAt(DEFINITION_INSTANT.plusSeconds(60))
        assertTrue("written after the definition", redrawn().single().tooltip!!.endsWith("(stale)"))
    }

    fun `test 定義が古すぎて読めない状態では 前の答えが残っていても ◆ を出さない`() {
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        assertEquals(1, drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT).size)
        val previous = definitions.state.value as DefinitionState.Ready
        definitions.emit(DefinitionState.Unavailable(DefinitionUnavailableReason.KatachiTooOld, previous))
        assertEquals(emptyList<DrawnMark>(), redrawn())
        definitions.emit(DefinitionState.Unavailable(DefinitionUnavailableReason.LoadFailed, previous))
        assertEquals("another failure keeps drawing the last answer", 1, redrawn().size)
    }

    fun `test 規則の文字の 型引数と アンパサンドは ツールチップで HTML として壊れず 読み上げの名前は元のまま`() {
        val rule = RuleRef("class Box<T> & List<String>", DeclarationSiteRef("ServiceRole.kt", 80))
        val declarations = listOf(
            roleFileDeclarations(
                service,
                fileDeclarations(GutterFixtures.SERVICE_PATH, declarationModel(SourceDeclarationKind.Class, "HealthService", 7, rules = listOf(rule))),
            ),
        )
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), declarations)
        myFixture.configureByText(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)
        val info = collectedInfos(myFixture.file).single()
        assertEquals(
            "katachi: domain.Service — allowed by class Box&lt;T&gt; &amp; List&lt;String&gt; (ServiceRole.kt:80)",
            info.lineMarkerTooltip,
        )
        assertEquals(
            "katachi: domain.Service — allowed by class Box<T> & List<String> (ServiceRole.kt:80)",
            info.createGutterRenderer()?.accessibleName,
        )
    }

    fun `test 定義ファイルの template に注入された Kotlin の断片には ◆ を出さない`() {
        val definitionFile = "Architecture.kt"
        myFixture.configureByText(definitionFile, "fun definitions() {\n    \"*UseCase\".ktFile().template {\n        \"interface SampleUseCase\"\n    }\n}\n")
        val manager = InjectedLanguageManager.getInstance(project)
        val host = PsiTreeUtil.findChildrenOfType(myFixture.file, KtStringTemplateExpression::class.java).first { it.text.contains("SampleUseCase") }
        val injected = manager.getInjectedPsiFiles(host).orEmpty().map { it.first.containingFile }.distinct().single()
        assertTrue(manager.isInjectedFragment(injected))
        // The definition answers for the fragment's path as well, so that only the provider's own check keeps it clear.
        ready(definitionFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        definitions.answer(Paths.get(injected.viewProvider.virtualFile.path), fileRoles(GutterFixtures.SERVICE_PATH, service))

        assertEquals("the fragment has no ◆", emptyList<DrawnMark>(), collectedDirectly(injected))
        assertTrue("the same answer does draw on the host, so the test can tell", collectedDirectly(myFixture.file).isNotEmpty())
    }

    fun `test 答えが無くなったら 本物の HighlightingRefresher が開いているファイルの ◆ を消す`() {
        useLocalFiles()
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        assertEquals(1, drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT).size)

        definitions.emit(DefinitionState.NotLoaded)

        assertEquals("the test does not restart the daemon: the refresher does", emptyList<DrawnMark>(), redrawnByRefresher())
    }

    fun `test Kotlin script にはファイル先頭に Role だけの ◆ が 1 つ`() {
        ready("build.gradle.kts", fileRoles("build.gradle.kts", service), allowedService())
        myFixture.configureByText("build.gradle.kts", "\nplugins {\n    kotlin(\"jvm\")\n}\nclass Local\n")
        // The light project cannot highlight a script (no script configuration; GutterSpikeTest): ask the provider itself.
        assertEquals(listOf(DrawnMark(2, "plugins", "katachi: domain.Service", isLeaf = true, hasMenu = true)), collectedDirectly(myFixture.file))
    }

    fun `test dumb mode でも同じ ◆ を出す`() {
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        myFixture.configureByText(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)
        val smart = collectedDirectly(myFixture.file)
        assertTrue(DumbService.isDumbAware(provider))
        val dumb = DumbModeTestUtils.computeInDumbModeSynchronously(project) { collectedDirectly(myFixture.file) }
        assertEquals(1, smart.size)
        assertEquals(smart, dumb)
    }
}
