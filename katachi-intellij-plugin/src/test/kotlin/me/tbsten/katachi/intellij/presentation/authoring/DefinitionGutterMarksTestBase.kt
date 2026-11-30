package me.tbsten.katachi.intellij.presentation.authoring

import me.tbsten.katachi.intellij.model.declarations
import me.tbsten.katachi.intellij.testing.declaredAt
import me.tbsten.katachi.intellij.testing.definitionModel
import me.tbsten.katachi.intellij.testing.englishAuthoring
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.roleModel
import me.tbsten.katachi.intellij.testing.withTemplate
import java.nio.file.Paths

abstract class DefinitionGutterMarksTestBase {
    internal val arch = module(":arch").id

    internal val file = "ServiceRole.kt"

    internal val root = Paths.get("/w/repo")

    internal val definitionFile = root.resolve("arch/src/test/kotlin/ServiceRole.kt")

    internal val both = DefinitionMenuAvailability(runCheck = true, refresh = true)

    internal fun files(n: Int) = (1..n).map { "core/service/Service$it.kt" }

    internal fun role(matched: List<String> = files(3), templated: Boolean = true, truncated: Boolean = false, count: Int? = null) = roleModel(
        "domain.Service",
        layoutEntry("core/service/*.kt", matchedFiles = matched).declaredAt(file, 3).let { entry ->
            val sized = entry.copy(truncated = truncated, matchedCount = count ?: entry.matchedCount)
            if (templated) sized.copy(template = me.tbsten.katachi.intellij.model.TemplateRef("domain.Service.service", "service", "Service", me.tbsten.katachi.intellij.model.DeclarationSiteRef(file, 4))) else sized
        },
    ).declaredAt(file, 2)

    internal fun bound(kind: AnchorKind, name: String, line: Int, vararg roles: me.tbsten.katachi.intellij.model.RoleModel): BoundAnchor =
        AnchorBinding.bind(listOf(Anchor(kind, name, line)), definitionModel(*roles).declarations(arch)).single()

    internal fun mark(role: me.tbsten.katachi.intellij.model.RoleModel = role(), stale: Boolean = false) =
        DefinitionGutterMarks.of(bound(AnchorKind.Role, "Service", 2, role), definitionFile, root, stale, englishAuthoring)!!

    internal fun shown(model: DefinitionMenuModel) = model.items.map {
        when (it) {
            is DefinitionMenuItem.Row -> it.text + (it.trailing?.let { t -> " | $t" } ?: "") + if (it.enabled) "" else " (disabled)"
            is DefinitionMenuItem.Section -> "== ${it.title}"
            is DefinitionMenuItem.Submenu -> "${it.text} > ${it.rows.map { r -> r.text }}"
            DefinitionMenuItem.Separator -> "---"
        }
    }

    // The same helper function called for two groups: two roles, written at the same lines of the definition file.
    internal fun twoRolesOfOneHelper() = listOf("a", "b").map { group ->
        roleModel("$group.Service", layoutEntry("$group/*Service.kt", matchedFiles = listOf("$group/X.kt")).declaredAt(file, 3).withTemplate("$group.Service.service", file, 4, title = "Service")).declaredAt(file, 2)
    }.toTypedArray()
}
