package me.tbsten.katachi.dsl

import me.tbsten.katachi.dsl.internal.FileConstraintDeclaration
import me.tbsten.katachi.dsl.internal.MetadataBuilder
import me.tbsten.katachi.dsl.internal.captureDeclarationSite
import me.tbsten.katachi.dsl.internal.fileConstraintDeclarationOf

/**
 * Receiver of `"RoleName".role { }`.
 *
 * [title], [summary], [description] and [documented] are extension properties over [Title],
 * [Summary], [Description] and [Documented], and a processor adds its own words the same way,
 * with `var RoleScope.owner by Owner`. They are imported by name, or with
 * `import me.tbsten.katachi.dsl.*`. [example] is a function, because it adds to [Examples]
 * rather than replacing it.
 *
 * ## Example 1: set a role's properties
 * ```kt
 * val arch = architecture {
 *     "domain".group {
 *         "UseCase".role {
 *             title = "Use case"
 *             summary = "A single app-specific behavior that happens on a screen"
 *             description = """
 *                 The UI calls use cases only; it never touches a repository directly.
 *             """.trimIndent()
 *             example("GetUserUseCase", "Fetches a user")
 *             example("SignOutUseCase")
 *             layout { "useCase" / "*UseCase".ktFile() }
 *         }
 *         "Generated".role {
 *             documented = false // left out of the generated documentation, still checked
 *             layout { "generated" { anyFile() } }
 *         }
 *     }
 * }
 * ```
 */
@KatachiDsl
public sealed interface RoleScope : MetadataScope, FileConstraintScope {
    /**
     * Adds a concrete example.
     *
     * Call it once per example; the examples are kept in the
     * order they were added. [description] may be left out when the name speaks for itself.
     */
    public fun example(name: String, description: String? = null)

    /**
     * Declares where files of this role may live. Call it once per place.
     *
     * The block is stored, not evaluated: see [LayoutDeclaration].
     *
     * @featured
     */
    public fun layout(block: LayoutScope.() -> Unit)
}

internal class RoleScopeImpl(private val roleName: String) : RoleScope {
    val metadata = MetadataBuilder()
    val layouts = mutableListOf<LayoutDeclaration>()

    val fileConstraints = mutableListOf<FileConstraintDeclaration>()

    // Accumulating, unlike the four properties above, so it reads the key back and appends.
    // The mechanism stays "one key, one value"; piling up is something this function does.
    override fun example(name: String, description: String?) {
        metadata[Examples] = metadata[Examples].orEmpty() + RoleExample(name, description)
    }

    override fun layout(block: LayoutScope.() -> Unit) {
        layouts += LayoutDeclaration(declaredAt = captureDeclarationSite(), block = block)
    }

    override fun fileConstraint(
        name: String?,
        declaredAt: DeclarationSite,
        scope: FileConstraintRange,
        check: FileConstraint,
    ) {
        // A role has no directory of its own: it lives wherever its `layout { }` blocks put it.
        if (scope == FileConstraintRange.DirectOnly) {
            throw KatachiFileConstraintDirectOnlyWithoutDirectoryException(name = name, declaredAt = declaredAt)
        }
        fileConstraints += fileConstraintDeclarationOf(
            name = name,
            declaredAt = declaredAt,
            scope = FileConstraintRange.Subtree,
            check = check,
        )
    }
}
