package me.tbsten.katachi.dsl.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.KatachiGlobSyntaxException
import me.tbsten.katachi.dsl.LayoutEntry
import me.tbsten.katachi.dsl.LayoutScopeImpl
import me.tbsten.katachi.dsl.ModuleResolver
import me.tbsten.katachi.dsl.Role

/**
 * Evaluates every `layout { }` block of every role and flattens them into one list.
 *
 * The `layout { }` blocks run here, so a mistake in one is thrown from this call. Entries come out in declaration order — roles in the order they were declared, and within
 * a role a directory before the entries below it.
 *
 * A role that declares the same path twice, which `/` chains sharing a prefix do all the
 * time, contributes one entry for it. Two *different* roles claiming the same path each
 * contribute their own entry: that is allowed, and both show up in the generated
 * documentation.
 *
 * ## Example 1: Read every path a definition declares, without touching a project
 * ```kt
 * import me.tbsten.katachi.dsl.kotlin.ktFile
 *
 * val projectArchitecture = architecture {
 *     "domain".group {
 *         "UseCase".role { layout { "useCase" / "*UseCase".ktFile() } }
 *     }
 * }
 *
 * val declaredPaths = projectArchitecture.flattenLayout().map { it.path }
 * ```
 *
 * @param moduleIndex the project's modules, which wildcard module paths are expanded against.
 *   By default no module is listed, so a wildcard module path stays as written; pass a real
 *   [ModuleIndex] to expand it to the modules that exist.
 * @throws KatachiGlobSyntaxException when a layout key cannot be read as a path pattern.
 */
@InternalKatachiApi
public fun Architecture.flattenLayout(
    moduleIndex: ModuleIndex = ModuleIndex.unresolved(moduleResolver),
): List<LayoutEntry> = evaluateLayout(moduleIndex).entries

internal fun Role.flattenLayout(
    moduleIndex: ModuleIndex = ModuleIndex.unresolved(ModuleResolver.Conventional),
): List<LayoutEntry> = evaluateLayout(moduleIndex).entries

// One evaluation yields both entries and constraints: evaluating twice would duplicate work and risk the two
// answers diverging.
internal class LayoutEvaluation(
    val entries: List<LayoutEntry>,
    val fileConstraints: List<DeclaredFileConstraint>,
    val resolver: ModuleResolver,
    // Only an expanded wildcard key makes the answer depend on the module list; see
    // ModuleIndex.reportingWildcardKeys.
    val readsModuleList: Boolean,
    val byRole: Map<Role, LayoutEvaluation> = emptyMap(),
)

// A role evaluated without reaching a wildcard module key is reused from `reusing` when resolvers match: its
// answer cannot depend on the module list.
internal fun Architecture.evaluateLayout(
    moduleIndex: ModuleIndex,
    reusing: LayoutEvaluation? = null,
): LayoutEvaluation {
    val reusable = reusing?.takeIf { it.resolver == moduleIndex.resolver }?.byRole.orEmpty()
    // `Role` declares no `equals`, so this is keyed by identity, as the walk's own map is.
    val byRole = LinkedHashMap<Role, LayoutEvaluation>()
    for (role in allRoles) {
        byRole[role] = reusable[role]?.takeUnless { it.readsModuleList } ?: role.evaluateLayout(moduleIndex)
    }
    val evaluated = byRole.values
    val entries = evaluated.flatMap { it.entries }
    if (allTemplateSets.isNotEmpty()) {
        // A member is checked against what the definition declares, not against which modules
        // this project has: a role under a wildcard module key expands to none of them in a
        // project that has no such module yet, and a set naming its template would then be
        // refused for the project's state rather than for a mistake in the definition.
        val unresolved = ModuleIndex.unresolved(moduleIndex.resolver)
        val declared = byRole.flatMap { (role, evaluation) ->
            if (evaluation.readsModuleList && !moduleIndex.keepsWildcardKeys) role.evaluateLayout(unresolved).entries else evaluation.entries
        }
        requireTemplateSetMembersResolve(allTemplateSets, declared)
    }
    return LayoutEvaluation(
        entries = entries,
        fileConstraints = evaluated.flatMap { it.fileConstraints },
        resolver = moduleIndex.resolver,
        readsModuleList = evaluated.any { it.readsModuleList },
        byRole = byRole,
    )
}

internal fun Role.evaluateLayout(moduleIndex: ModuleIndex): LayoutEvaluation {
    var readsModuleList = false
    val index = moduleIndex.reportingWildcardKeys { readsModuleList = true }
    val entries = LinkedHashMap<EntryKey, LayoutEntry>()
    // Which entry each node produced. `LayoutNode` overrides neither `equals` nor `hashCode`,
    // so this is keyed by identity — which is what is wanted: two sibling declarations of the
    // same name are two nodes that happen to fold into one entry, not one node.
    val byNode = mutableMapOf<LayoutNode, EntryKey>()
    val roots = mutableListOf<LayoutNode>()
    val sites = mutableListOf<FileConstraintSite>()

    for (declaration in layouts) {
        val root = LayoutNode(segment = "", declaredAt = declaration.declaredAt, isFile = false)
        // A layout katachi ships has no frame of the user's in it while it runs, so every line
        // it declares is pinned to where its `layout { }` was declared: the user's call that
        // brought the role in, rather than whoever happened to start the check.
        val pinnedSite = declaration.declaredAt.takeIf { isWrittenByKatachi(declaration.block) }
        val scope = LayoutScopeImpl(root, index, sites = sites, pinnedSite = pinnedSite)
        scope.apply(declaration.block)
        // Directly under `layout { }` there is no directory block to close the site, so the
        // root closes it: such a constraint owns that one block and not the role's others.
        scope.closeSite(owned = listOf(root), anchor = null)
        collectInto(
            entries = entries,
            node = root,
            prefix = emptyList(),
            role = this,
            byNode = byNode,
            modulePath = null,
            inModule = emptyList(),
            captures = CaptureTrail.EMPTY,
        )
        roots += root
    }

    requireTemplatesAreWellFormed(this, byNode.keys)
    requireDistinctFileConstraintNames(qualifiedName, fileConstraints + sites.flatMap { it.declarations })

    return LayoutEvaluation(
        entries = entries.values.toList(),
        fileConstraints = buildList {
            // The role's own constraints first: they are the widest thing said about it, and
            // they are written above the `layout { }` blocks in the definition too.
            addAll(declaredFileConstraintsOf(this@evaluateLayout, fileConstraints, roots, null, entries, byNode))
            for (site in sites) {
                addAll(
                    declaredFileConstraintsOf(
                        role = this@evaluateLayout,
                        declarations = site.declarations,
                        owned = site.owned,
                        anchor = site.anchor,
                        entries = entries,
                        byNode = byNode,
                    ),
                )
            }
        },
        resolver = moduleIndex.resolver,
        readsModuleList = readsModuleList,
    )
}
