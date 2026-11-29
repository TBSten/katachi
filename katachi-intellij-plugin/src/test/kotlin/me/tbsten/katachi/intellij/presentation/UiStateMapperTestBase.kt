package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.model.DescriptionSnapshot
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.model.TemplateModel
import me.tbsten.katachi.intellij.testing.booleanParam
import me.tbsten.katachi.intellij.testing.branch
import me.tbsten.katachi.intellij.testing.file
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.previewFailed
import me.tbsten.katachi.intellij.testing.stringParam
import me.tbsten.katachi.intellij.testing.template
import java.time.Instant

abstract class UiStateMapperTestBase {
    internal val now = Instant.parse("2026-09-27T10:00:00Z")

    internal val arch = module(":arch")

    internal val repository = template(
        "data.Repository",
        parameters = listOf(stringParam("name"), booleanParam("withImpl"), stringParam("implSuffix", default = "Impl")),
        files = listOf(file("\${name}Repository.kt"), file("\${name}Repository\${implSuffix}.kt")),
        branches = listOf(branch("withImpl", "false", removedFiles = listOf("\${name}Repository\${implSuffix}.kt"), removedParameters = listOf("implSuffix"))),
        title = "リポジトリ",
    )

    internal val service = template("domain.Service", files = listOf(file("\${name}Service.kt")))

    internal val broken = previewFailed("data.Cache")

    internal fun ready(vararg modules: Pair<KatachiModule, List<TemplateModel>>) = KatachiScreenState(
        phase = ScreenPhase.Ready,
        modules = modules.map { it.first },
        snapshots = modules.map { (module, templates) -> DescriptionSnapshot(module, "0.3.0", templates, now.minusSeconds(600)) },
    )

    /** A project whose modules run katachi 0.2.x: templates only, no definition (design T-8). */
    internal fun readyOn02(vararg modules: Pair<KatachiModule, List<TemplateModel>>) = ready(*modules).let { state ->
        state.copy(snapshots = state.snapshots.map { it.copy(katachiVersion = "0.2.1") })
    }

    internal fun KatachiScreenState.then(vararg intents: KatachiIntent) = intents.fold(this) { s, i -> applyFormIntent(s, i)!! }

    internal fun id(template: TemplateModel, module: KatachiModule = arch) = TemplateId(module.id, template.template)

    internal fun check(template: TemplateModel) = KatachiIntent.ToggleCheck(id(template))

    internal fun input(template: TemplateModel, name: String, value: String) = KatachiIntent.Input(FieldId(id(template), name), value)

    internal fun ui(state: KatachiScreenState) = uiStateOf(state, JapaneseKatachiStrings, now)

    internal fun list(state: KatachiScreenState): ListUi = (ui(state).body as? BodyUi.Listing)?.list ?: error("not a list: ${ui(state).body}")

    internal fun ListUi.row(template: TemplateModel): TemplateRowUi =
        items.firstNotNullOf { (it as? ListItemUi.Row)?.row?.takeIf { row -> row.id.template == template.template } }

    internal fun TemplateRowUi.form(): FormUi = (body as? RowBodyUi.Form)?.form ?: error("no form: $body")

    internal fun FormUi.field(name: String): FieldUi = fields.first { it.id.parameterName == name }

    // katachi 0.2.x (design T-8): a module with the templates task only. `ready` builds exactly that.
    internal val tooOldBanner = { state: KatachiScreenState -> list(state).banners.firstOrNull { it.dismiss == KatachiIntent.DismissTooOld } }
}
