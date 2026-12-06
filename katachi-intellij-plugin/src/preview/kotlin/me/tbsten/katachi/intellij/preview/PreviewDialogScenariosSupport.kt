package me.tbsten.katachi.intellij.preview

import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.presentation.FieldUi
import me.tbsten.katachi.intellij.presentation.LinkUi

internal val forComponent = idOf(arch, component)

internal fun fieldId(name: String) = FieldId(forComponent, name)

internal fun text(
    name: String,
    value: String = "",
    required: Boolean = false,
    placeholder: String? = null,
    error: String? = null,
    number: Boolean = false,
    hint: String? = null,
) = FieldUi.Text(fieldId(name), name, required, value, placeholder, number, error, LinkUi.None, isMultiline = null, multilineTooltip = null, hint = hint)

internal fun flag(name: String, checked: Boolean = true) = FieldUi.Bool(fieldId(name), name, checked, LinkUi.None)

internal fun choice(name: String, options: List<String>, selected: Int = -1, error: String? = null) =
    FieldUi.Choice(fieldId(name), name, isRequired = true, options, selected, "選んでください", error, LinkUi.None)

internal val templateTitles = listOf("画面の部品", "画面", "リポジトリ", "ユースケース", "サービス", "ナビゲーション")

internal val basePath = "ui/src/main/kotlin/com/example/ui/user"

/** Twelve parameters, one of every kind, the first one still empty (the cursor starts there). */
internal val manyFields = listOf(
    text("name", required = true),
    text("label", placeholder = "\${name}"),
    text("columns", value = "2", number = true),
    choice("kind", listOf("Compose", "View", "Internal")),
    flag("preview"),
    text("item", placeholder = "String"),
    text("implSuffix", placeholder = "Impl"),
    flag("withImpl", checked = false),
    text("description", placeholder = "画面の説明"),
    text("packageSuffix", placeholder = "\${name}"),
    text("tag", placeholder = "ui"),
    text("owner", placeholder = "team-a"),
)

internal const val LONG_ROOT = "feature/notification-settings/src/commonMain/kotlin/com/example/katachi/sample/feature/notificationsettings/presentation/detail/component"
