package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.model.GradleFailure
import me.tbsten.katachi.intellij.model.LoadFailure
import me.tbsten.katachi.intellij.testing.cast
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.template
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The errors and banners the UI state shows. */
class UiStateMapperErrorsTest : UiStateMapperTestBase() {
    @Test
    fun `同期が古いときのエラーは同期する導線を出す`() {
        val failure = LoadFailure.Gradle(GradleFailure.TaskNotFound(":arch:katachiInternalTemplatesJson", listOf("Task not found")))
        val body = ui(KatachiScreenState(phase = ScreenPhase.LoadError(failure, emptyList()))).body.cast<BodyUi.Error>()
        assertTrue(body.message.actions.any { it.intent == KatachiIntent.SyncGradle })
        assertEquals(false, body.message.details?.isOpen)
    }

    @Test
    fun `katachi が定義を読めなかったときの失敗は 専用の見出しと 誤りの文と 読み直す導線を出す`() {
        val failure = LoadFailure.Gradle(GradleFailure.DefinitionRejected(emptyList(), listOf("`.template { }` is attached to a wildcard.")))
        val message = ui(KatachiScreenState(phase = ScreenPhase.LoadError(failure, emptyList()))).body.cast<BodyUi.Error>().message

        assertEquals(listOf("katachi が定義を読めませんでした。", "誤りのある行は定義ファイルに下線で示しています。メッセージは詳細にあります。"), message.body)
        assertTrue(message.actions.any { it.intent == KatachiIntent.Reload })
        assertEquals(listOf("`.template { }` is attached to a wildcard."), message.details?.lines)
    }

    @Test
    fun `キャッシュがあるときの読み込み失敗と定義の変更と消えたテンプレートは帯で出す`() {
        val state = ready(arch to listOf(service)).copy(
            loadErrorBanner = LoadFailure.Cancelled,
            removedTemplates = listOf(id(repository)),
            view = ViewState(definitionChanged = true),
        )
        // `ready` is a templates-only (katachi 0.2.x) module, so the last band is T-8's.
        assertEquals(listOf(BannerKind.Error, BannerKind.Info, BannerKind.Warning, BannerKind.Info), list(state).banners.map { it.kind })
        assertEquals("Repository は定義から無くなりました（チェックを外しました）", list(state).banners[2].text)
        assertEquals(KatachiIntent.DismissTooOld, list(state).banners.last().dismiss)
    }

    @Test
    fun `0_2 系の定義モジュールだけなら一覧の上に katachi 0_3 以降が必要という帯と更新手順を出す`() {
        val banner = tooOldBanner(readyOn02(arch to listOf(service))) ?: error("no band")

        assertEquals(BannerKind.Info, banner.kind)
        assertEquals("ガターと違反の表示には katachi 0.3 以降が必要です（いま 0.2.1）", banner.text)
        assertEquals(listOf(ActionUi("更新手順を見る", KatachiIntent.OpenDocs(DocsPage.Update))), banner.actions)
    }

    @Test
    fun `帯の版は英語の IDE では英語で、版が分からなければ括弧ごと省く`() {
        val unknown = ready(arch to listOf(service)).let { it.copy(snapshots = it.snapshots.map { snapshot -> snapshot.copy(katachiVersion = null) }) }
        val banner = list(unknown).banners.single { it.dismiss == KatachiIntent.DismissTooOld }
        val english = ((uiStateOf(unknown, EnglishKatachiStrings, now).body as BodyUi.Listing).list.banners).single { it.dismiss == KatachiIntent.DismissTooOld }

        assertEquals("ガターと違反の表示には katachi 0.3 以降が必要です", banner.text)
        assertEquals("The gutter and violation marks need katachi 0.3 or later", english.text)
    }

    @Test
    fun `帯の ✕ のあとは同じプロジェクトの間は出さない`() {
        val old = readyOn02(arch to listOf(service))
        assertNotNull(tooOldBanner(old))
        val dismissed = applyViewIntent(old.view, KatachiIntent.DismissTooOld) ?: error("not a view intent")

        assertNull(tooOldBanner(old.copy(view = dismissed)))
    }

    @Test
    fun `定義を読める 0_3 のモジュールが1つでもあれば帯を出さない`() {
        val current = arch.copy(capabilities = setOf(me.tbsten.katachi.intellij.model.KatachiCapability.Definition, me.tbsten.katachi.intellij.model.KatachiCapability.Templates))
        val state = ready(current to listOf(service), module(":legacy") to listOf(broken))
        val withDefinition = state.copy(
            snapshots = state.snapshots.map { snapshot ->
                if (snapshot.module.id == current.id) snapshot.copy(definition = me.tbsten.katachi.intellij.testing.definitionModel()) else snapshot
            },
        )

        assertNull(tooOldBanner(withDefinition))
    }
}
