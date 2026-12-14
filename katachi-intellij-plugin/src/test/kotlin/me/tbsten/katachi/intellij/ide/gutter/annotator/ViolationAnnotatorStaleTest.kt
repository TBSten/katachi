package me.tbsten.katachi.intellij.ide.gutter.annotator

import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.DumbService
import com.intellij.testFramework.DumbModeTestUtils
import me.tbsten.katachi.intellij.model.SarifLevel
import me.tbsten.katachi.intellij.model.ViolationsState
import me.tbsten.katachi.intellij.presentation.gutter.AnnotationSeverity
import me.tbsten.katachi.intellij.testing.AnnotationFixtures
import me.tbsten.katachi.intellij.testing.DEFINITION_INSTANT
import java.util.concurrent.TimeUnit

/** Violations from old or unreadable checks, ones on the definition side, and the setting that hides them. */
internal class ViolationAnnotatorStaleTest : ViolationAnnotatorTestBase() {
    fun `test 定義側の違反は 検査が古ければ 1 段弱い色で stale と付く`() {
        open("UseCaseRole.kt", (1..8).joinToString("\n") { "// line $it" })
        checkRan(listOf(AnnotationFixtures.missingFile(pathOf("UseCaseRole.kt"), line = 4)), stale = true)

        val drawn = annotated().single()

        assertEquals(HighlightSeverity.WARNING, drawn.severity)
        assertTrue(drawn.description, drawn.description.startsWith("(stale) katachi: [MissingFile]"))
    }

    fun `test 定義側の違反で 報告に行が無いものは 描かない`() {
        open("UseCaseRole.kt", (1..8).joinToString("\n") { "// line $it" })
        val withoutLine = AnnotationFixtures.missingFile(pathOf("UseCaseRole.kt"))
        checkRan(listOf(withoutLine.copy(location = withoutLine.location?.copy(startLine = null))))

        assertEquals(emptyList<DrawnAnnotation>(), annotated())
    }

    fun `test 古い検査は 1 段弱い色で ホバーの先頭に stale と付く`() {
        openSource()
        checkRan(listOf(AnnotationFixtures.unsatisfied(path, "HealthService", line = 3), AnnotationFixtures.unsatisfied(path, "HealthCache", line = 7, level = SarifLevel.Warning)), stale = true)
        val drawn = annotated()
        assertEquals(listOf(HighlightSeverity.WARNING, HighlightSeverity.WEAK_WARNING), drawn.map { it.severity })
        assertTrue(drawn.all { it.description.startsWith("(stale) katachi: ") })
    }

    fun `test 読めなくなった SARIF の前の答えも 古いものとして描く`() {
        openSource()
        val before = ViolationsState.Ready(listOf(AnnotationFixtures.unsatisfied(path, "HealthService", line = 3)), DEFINITION_INSTANT, stale = false, paths = listOf(LIGHT_SARIF))
        violations.emit(ViolationsState.Unreadable(LIGHT_SARIF, "cut off", before))
        val drawn = annotated().single()
        assertEquals(HighlightSeverity.WARNING, drawn.severity)
        assertTrue(drawn.description, drawn.description.startsWith("(stale) "))
    }

    fun `test 検査していない間と 読めない SARIF に前の答えが無いときは 何も描かない`() {
        openSource()
        violations.emit(ViolationsState.NotRun)
        assertEquals(emptyList<DrawnAnnotation>(), annotated())
        violations.emit(ViolationsState.Unreadable(LIGHT_SARIF, "cut off", previous = null))
        assertEquals(emptyList<DrawnAnnotation>(), annotated())
    }

    fun `test 設定で消すと 何も描かず 付けると また描く`() {
        openSource()
        checkRan(listOf(AnnotationFixtures.unsatisfied(path, "HealthService", line = 3)))
        showViolations = false
        assertEquals(emptyList<DrawnAnnotation>(), annotated())
        showViolations = true
        assertEquals(listOf("HealthService"), annotated().map { it.text })
    }

    fun `test 定義モジュールが無いプロジェクトでは 何も描かない`() {
        openSource()
        checkRan(listOf(AnnotationFixtures.unsatisfied(path, "HealthService", line = 3)))
        hasDefinitionModule = false
        assertEquals(emptyList<DrawnAnnotation>(), annotated())
    }

    fun `test dumb mode でも 注釈を組み立てられ 注釈は DumbAware`() {
        val file = openSource()
        checkRan(listOf(AnnotationFixtures.unsatisfied(path, "HealthService", line = 3), AnnotationFixtures.unchecked(path)))
        assertTrue(DumbService.isDumbAware(annotator))
        // doHighlighting() does not return in dumb mode in the test environment (the daemon waits for smart mode): the annotator is driven directly.
        val planned = DumbModeTestUtils.computeInDumbModeSynchronously(project) {
            val input = runReadActionBlocking { annotator.collectInformation(file, myFixture.editor, false) }
            // The daemon calls doAnnotate on a background thread and holds no read action for it: the annotator takes its own.
            ApplicationManager.getApplication().executeOnPooledThread<AnnotatorOutput?> { annotator.doAnnotate(input) }.get(30, TimeUnit.SECONDS)
        }
        val annotations = planned?.annotations ?: throw AssertionError("nothing was worked out in dumb mode")
        assertEquals(listOf("HealthService", null), annotations.map { planned -> planned.range?.let { myFixture.editor.document.getText(it) } })
        assertEquals(listOf(AnnotationSeverity.Error, AnnotationSeverity.Error), annotations.map { it.severity })
    }
}
