package me.tbsten.katachi.intellij.presentation.gutter

import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DeclarationVerdict
import me.tbsten.katachi.intellij.model.Freshness
import me.tbsten.katachi.intellij.model.GradleFailure
import me.tbsten.katachi.intellij.model.LoadFailure
import me.tbsten.katachi.intellij.model.RuleRef
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.model.StaleReason
import me.tbsten.katachi.intellij.testing.ALL_ACTIONS
import me.tbsten.katachi.intellij.testing.DEFINITION_INSTANT
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.englishGutter
import me.tbsten.katachi.intellij.testing.fileDeclarations
import me.tbsten.katachi.intellij.testing.fileRoles
import me.tbsten.katachi.intellij.testing.japaneseGutter
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.markOf
import me.tbsten.katachi.intellij.testing.menuInputOf
import me.tbsten.katachi.intellij.testing.roleFileDeclarations
import me.tbsten.katachi.intellij.testing.roleModel
import me.tbsten.katachi.intellij.testing.shown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Paths

/**
 * The gutter of a source file under the Japanese language pack: the ◆'s tooltip, its menu and the hover of a violation say their
 * own words in Japanese, and quote what katachi wrote (a rule, the report's message) as it is. The English texts are the ones the
 * other tests of this package compare with.
 */
class GutterJapaneseTextsTest : GutterJapaneseTextsTestBase() {
    @Test
    fun `メンバが check で違反になる許可済みの宣言は ツールチップにその件数を足す`() {
        fun member(name: String, verdict: DeclarationVerdict) = allowed.copy(kind = SourceDeclarationKind.Val, name = name, line = 8, verdict = verdict, rules = emptyList())
        val withMembers = allowed.copy(members = listOf(member("id", DeclarationVerdict.Unexpected), member("name", DeclarationVerdict.Allowed), member("age", DeclarationVerdict.Unexpected)))
        assertEquals("katachi: domain.Service — class HealthService (ServiceRole.kt:80) で許可, メンバ 2 件が check で違反", tooltip(withMembers, strings = japaneseGutter))
        assertEquals("katachi: domain.Service — allowed by class HealthService (ServiceRole.kt:80), 2 members are rejected by the check", tooltip(withMembers, strings = englishGutter))
        val one = allowed.copy(members = listOf(member("id", DeclarationVerdict.Unexpected)))
        assertEquals("katachi: domain.Service — allowed by class HealthService (ServiceRole.kt:80), 1 member is rejected by the check", tooltip(one, strings = englishGutter))
        val clean = allowed.copy(members = listOf(member("id", DeclarationVerdict.Allowed)))
        assertEquals("katachi: domain.Service — allowed by class HealthService (ServiceRole.kt:80)", tooltip(clean, strings = englishGutter))
    }

    @Test
    fun `日本語の ◆ のツールチップは 許可した行を引いたまま 許可と古さを日本語で言う`() {
        assertEquals("katachi: domain.Service — class HealthService (ServiceRole.kt:80) で許可", tooltip(strings = japaneseGutter))
        assertEquals("katachi: domain.Service — class HealthService (ServiceRole.kt:80) で許可（変更の前の結果）", tooltip(stale = true, strings = japaneseGutter))
        assertEquals("katachi: domain.Service — allowed by class HealthService (ServiceRole.kt:80) (stale)", tooltip(stale = true, strings = englishGutter))
    }

    @Test
    fun `日本語の ◆ のツールチップは 禁止 形の違い どの行も許さない 新しい判定 を日本語で言う`() {
        val prohibited = declarationModel(SourceDeclarationKind.Class, "HealthService", 7, DeclarationVerdict.Prohibited, rules = listOf(RuleRef("not.class *Cache", null)))
        val mismatched = declarationModel(SourceDeclarationKind.Class, "HealthService", 7, DeclarationVerdict.Mismatched, rules = listOf(GutterFixtures.SERVICE_RULE), difference = "must be public")
        val unexpected = declarationModel(SourceDeclarationKind.Class, "HealthService", 7, DeclarationVerdict.Unexpected)
        val unknown = declarationModel(SourceDeclarationKind.Class, "HealthService", 7, DeclarationVerdict.Unknown("Waived"), rules = emptyList())
        assertEquals("katachi: domain.Service — not.class *Cache で禁止", tooltip(prohibited, strings = japaneseGutter))
        assertEquals("katachi: domain.Service — class HealthService (ServiceRole.kt:80) と合いません: must be public", tooltip(mismatched, strings = japaneseGutter))
        assertEquals("katachi: domain.Service — ktFileContent のどの行も許可していません（検査では UnsatisfiedFileConstraint）", tooltip(unexpected, strings = japaneseGutter))
        assertEquals("katachi: domain.Service — 新しい katachi の判定: Waived", tooltip(unknown, strings = japaneseGutter))
        assertEquals("katachi: domain.Service — judged Waived by a newer katachi", tooltip(unknown, strings = englishGutter))
    }

    @Test
    fun `定義を読み直せなかった ◆ の 2 行目は 日本語で理由を言い Gradle の行はそのまま引く`() {
        val roles = fileRoles("a/A.kt", roleModel("domain.Service", layoutEntry("a/A.kt")), freshness = Freshness.Stale(DEFINITION_INSTANT, StaleReason.ReloadFailed(LoadFailure.Gradle(GradleFailure.CompilationFailed(emptyList())))))
        val marks = GutterMarks.of(GutterInput(roles, emptyList(), emptyList(), SourceFileKind.Other, stale = true), japaneseGutter)
        assertEquals("katachi: domain.Service\n定義を読み直せませんでした: 定義がコンパイルできません", marks.single().tooltip)
        val other = GutterTooltips.summary(LoadFailure.Gradle(GradleFailure.Other(listOf("Could not connect to the daemon"))), japaneseGutter)
        assertEquals("Could not connect to the daemon", other)
        assertEquals("Gradle の実行に失敗しました", GutterTooltips.summary(LoadFailure.Gradle(GradleFailure.Other(emptyList())), japaneseGutter))
    }

    @Test
    fun `読み直しの失敗の理由は 日本語ではどれも日本語の 1 行になる`() {
        val json = Paths.get("/w/definition.json")
        val failures = listOf(
            LoadFailure.Gradle(GradleFailure.CompilationFailed(emptyList())),
            LoadFailure.Gradle(GradleFailure.TaskNotFound(":arch:katachiInternalDefinitionJson", emptyList())),
            LoadFailure.Gradle(GradleFailure.ArchitectureNotSet(emptyList())),
            LoadFailure.Gradle(GradleFailure.ProcessorRejected("IllegalArgumentException", listOf("unknown arg"))),
            LoadFailure.JsonMissing(json),
            LoadFailure.MalformedJson(json, "EOF"),
            LoadFailure.IncompatibleJson(json, "roles[0]", "missing key"),
            LoadFailure.Cancelled,
        )
        for (failure in failures) {
            val summary = GutterTooltips.summary(failure, japaneseGutter)
            assertTrue("$failure: $summary", JAPANESE.containsMatchIn(summary))
            assertFalse("$failure: $summary", summary.contains('\n'))
        }
        assertEquals("katachi { architecture } が設定されていません", GutterTooltips.summary(failures[2], japaneseGutter))
    }

    @Test
    fun `日本語の ◆ のメニューは 行の並びと飛び先が英語と同じで 文言だけが日本語`() {
        val (_, input) = mark()
        val japanese = MenuModel.of(input, ALL_ACTIONS, japaneseGutter)
        val english = MenuModel.of(input, ALL_ACTIONS, englishGutter)
        assertEquals(
            listOf(
                "== この宣言",
                "許可しているルールへ移動: class HealthService | ServiceRole.kt:80",
                "== Role: domain.Service",
                "Role の定義へ移動 | ServiceRole.kt:1",
                "同じ Role のファイルを開く（1） >",
                "  LegacyStatusService.kt | src/main/kotlin/com/example/service",
                "テンプレートから新しく作る…",
                "== プロジェクト全体",
                "検査を実行（:arch:test）",
            ),
            japanese.shown(),
        )
        assertEquals(english.rows().map { it.target to it.enabled }, japanese.rows().map { it.target to it.enabled })
        assertEquals("許可されています — class HealthService", japanese.title)
    }

    @Test
    fun `日本語のメニューは 足りない宣言 古さ 検査中 見つからない宣言元 も日本語で言う`() {
        val missing = listOf(RuleRef("class DefaultGetUser", DeclarationSiteRef("ServiceRole.kt", 82)))
        val (_, staleInput) = mark(stale = true, missing = missing)
        val staleMenu = MenuModel.of(staleInput, ALL_ACTIONS.copy(checkRunning = true), japaneseGutter)
        val stale = staleMenu.shown()
        assertEquals("定義を読み直す", stale.first())
        assertEquals("許可されています（変更の前の結果） — class HealthService", staleMenu.title)
        assertTrue(
            stale.toString(),
            stale.containsAll(
                listOf(
                    "== このファイルに足りない宣言（1）",
                    "ルールへ移動: class DefaultGetUser | ServiceRole.kt:82",
                    "同じ Role のファイルを開く（1、変更の前の結果） >",
                    "(disabled) 検査中…",
                ),
            ),
        )

        val (_, input) = mark()
        val unresolved = input.copy(unresolved = mapOf(GutterFixtures.SERVICE_RULE.declaredAt!! to "no file of that name"))
        val shown = MenuModel.of(unresolved, ALL_ACTIONS, japaneseGutter).shown()
        assertEquals("(disabled) 許可しているルールへ移動: class HealthService | （宣言元を特定できません: no file of that name）", shown[1])
    }

    @Test
    fun `日本語のメニューは どの行も許さない宣言と 判定がまだの宣言も日本語で言う`() {
        val unexpected = declarationModel(SourceDeclarationKind.Class, "HealthService", 7, DeclarationVerdict.Unexpected)
        val (_, input) = mark(unexpected)
        val rejected = MenuModel.of(input, ALL_ACTIONS, japaneseGutter)
        assertEquals("許可リスト（ktFileContent）へ移動 | ServiceRole.kt:73", rejected.shown()[1])
        assertEquals("許可されていません — class HealthService", rejected.title)

        val roles = fileRoles(path, service)
        val notComputed = markOf(roles, listOf(healthService), listOf(roleFileDeclarations(service, fileDeclarations(path))))
        assertEquals("定義を読み直して、何が許可しているかを見る", MenuModel.of(menuInputOf(notComputed, roles), ALL_ACTIONS, japaneseGutter).rows().first().text)
    }

    @Test
    fun `兄弟が多いときの残りの行は 日本語では ほか N ファイル と言い 数を区切らない`() {
        val files = (1..1250).map { "src/main/kotlin/com/example/service/S$it.kt" }
        val many = roleModel("domain.Service", layoutEntry(path, matchedFiles = listOf(path) + files))
        val (_, input) = mark(role = many)
        assertTrue(MenuModel.of(input, ALL_ACTIONS, japaneseGutter).shown().contains("  (disabled) … ほか 1235 ファイル"))
        assertTrue(MenuModel.of(input, ALL_ACTIONS, englishGutter).shown().contains("  (disabled) … and 1235 more"))
    }
}
