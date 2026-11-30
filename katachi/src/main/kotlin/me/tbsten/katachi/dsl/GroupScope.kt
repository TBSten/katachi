package me.tbsten.katachi.dsl

import me.tbsten.katachi.dsl.internal.DeclaredNames
import me.tbsten.katachi.dsl.internal.TemplateSetDeclaration
import me.tbsten.katachi.dsl.internal.MetadataBuilder
import me.tbsten.katachi.dsl.internal.captureDeclarationSite
import me.tbsten.katachi.dsl.internal.declareGroup
import me.tbsten.katachi.dsl.internal.declareRole
import me.tbsten.katachi.dsl.internal.declareTemplateSet

/**
 * Receiver of `"name".group { }`. Holds nested groups and roles.
 *
 * [title], [summary], [description] and [documented] are extension properties over the [Title],
 * [Summary], [Description] and [Documented] metadata keys, the same way the role block's are and
 * the same way a processor adds its own word (`var GroupScope.diffWeight by DiffWeight`). They
 * are spelled and mean exactly what they do on a role: a group is a thing a reader arrives at
 * and asks "what is this" about, and answering that in two different vocabularies would be two
 * things to learn for one question. Being extensions, each is imported by name, or with
 * `import me.tbsten.katachi.dsl.*`.
 *
 * ## Example 1: declare nested groups and roles
 * ```kt
 * val arch = architecture {
 *     "domain".group {
 *         title = "Domain"
 *         summary = "The rules of the product, with nothing about how they are delivered"
 *         description = """
 *             ### What does not belong here
 *             - Anything about how the product is delivered
 *         """.trimIndent()
 *         "UseCase".role { }
 *         "model".group { }
 *     }
 *     "build".group {
 *         documented = false // left out of the generated documentation, still checked
 *     }
 * }
 * ```
 */
@KatachiDsl
public sealed interface GroupScope : DeclarationContainerScope

internal class GroupScopeImpl(private val path: List<String>) : GroupScope {
    val metadata = MetadataBuilder()

    val groups = mutableListOf<Group>()
    val roles = mutableListOf<Role>()
    val templateSets = mutableListOf<TemplateSetDeclaration>()

    // One namespace for groups and roles alike, the same as the root of `architecture { }`.
    // `"x".group { "domain".group { }; "domain".role { } }` gives both the qualified name
    // "x/domain", so a reference to it could not say which one it means.
    private val declaredNames = DeclaredNames()

    override fun String.group(block: GroupScope.() -> Unit) {
        declareGroupAt(name = this, declaredAt = captureDeclarationSite(), block = block)
    }

    override fun String.role(block: RoleScope.() -> Unit) {
        declareRoleAt(name = this, declaredAt = captureDeclarationSite(), block = block)
    }

    override fun String.templateSet(block: TemplateSetScope.() -> Unit) {
        declareTemplateSetAt(name = this, declaredAt = captureDeclarationSite(), block = block)
    }

    fun declareGroupAt(name: String, declaredAt: DeclarationSite, block: GroupScope.() -> Unit) {
        groups += declareGroup(
            name = name,
            parentPath = path,
            declaredAt = declaredAt,
            declaredNames = declaredNames,
            block = block,
        )
    }

    fun declareRoleAt(name: String, declaredAt: DeclarationSite, block: RoleScope.() -> Unit) {
        roles += declareRole(
            name = name,
            groupPath = path,
            declaredAt = declaredAt,
            declaredNames = declaredNames,
            block = block,
        )
    }

    fun declareTemplateSetAt(name: String, declaredAt: DeclarationSite, block: TemplateSetScope.() -> Unit) {
        templateSets += declareTemplateSet(
            name = name,
            groupPath = path,
            declaredAt = declaredAt,
            declaredNames = declaredNames,
            block = block,
        )
    }
}
