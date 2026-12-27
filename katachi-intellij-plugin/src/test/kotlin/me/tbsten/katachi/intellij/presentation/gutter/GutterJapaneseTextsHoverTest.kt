package me.tbsten.katachi.intellij.presentation.gutter

import me.tbsten.katachi.intellij.testing.AnnotationFixtures
import me.tbsten.katachi.intellij.testing.englishGutter
import me.tbsten.katachi.intellij.testing.japaneseGutter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Paths

/** The Japanese hover text of a violation, and that every Japanese text is Japanese. */
class GutterJapaneseTextsHoverTest : GutterJapaneseTextsTestBase() {
    @Test
    fun `日本語の違反のホバーは 制約と Role と宣言元を日本語の文で言い 報告のメッセージはそのまま続ける`() {
        val file = Paths.get("/project/arch/src/main/kotlin/com/example/service/HealthService.kt")
        val violation = AnnotationFixtures.unsatisfied(file, "HealthService", line = 7)
        val target = ViolationBinding.targetOf(violation)
        assertEquals(
            "katachi: \"${AnnotationFixtures.CONSTRAINT}\" (domain.Service) が HealthService を拒否 — 宣言元: ServiceRole.kt:94\n" + violation.message,
            ViolationAnnotations.hoverOf(violation, target, stale = false, japaneseGutter),
        )
        val bare = violation.copy(properties = mapOf("declaration" to "HealthService"))
        assertEquals("katachi: HealthService は許可されていません\n" + bare.message, ViolationAnnotations.hoverOf(bare, target, stale = false, japaneseGutter))
        val missing = AnnotationFixtures.missing(file, declaredAt = "ServiceRole.kt:94")
        assertEquals(
            "（変更の前の結果）katachi: [UnsatisfiedFileConstraint] Missing: class DefaultGetUserUseCase : GetUserUseCase (ServiceRole.kt:94)",
            ViolationAnnotations.hoverOf(missing, AnnotationTarget.FileLevel, stale = true, japaneseGutter),
        )
    }

    @Test
    fun `日本語の文言はどれも日本語の文字を含み 英語の文言は日本語を含まず どちらも引数を埋め残さない`() {
        val exceptions = setOf("roleSection", "underRole") // `Role: X`: Role is the DSL's word in both languages.
        for ((name, text) in textsOf(japaneseGutter)) {
            assertFalse("ja $name: $text", PLACEHOLDER.containsMatchIn(text))
            if (name !in exceptions) assertTrue("ja $name: $text", JAPANESE.containsMatchIn(text))
        }
        for ((name, text) in textsOf(englishGutter)) {
            assertFalse("en $name: $text", PLACEHOLDER.containsMatchIn(text) || JAPANESE.containsMatchIn(text))
        }
    }
}
