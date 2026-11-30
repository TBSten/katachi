package me.tbsten.katachi.test.architecture.library.testing.architecturetest.architecturedefinition

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.katachi.KatachiDefinitionRoleConfig
import me.tbsten.katachi.konsist.katachi.katachiDefinition
import me.tbsten.katachi.test.architecture.ARCHITECTURE_TEST_ROOT_PACKAGE
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

// The entry, the group and role files and the spec that runs the definition are laid out and checked by
// katachi-konsist's katachiDefinition(): the recommended shape, with this repository's texts and one import rule.
// Its roles are declared at this call, as gradle()'s are at its own (DeclarationSiteSpec), so the call fits one line.
fun DeclarationContainerScope.architectureDefinitionGroup() =
    katachiDefinition(ARCHITECTURE_TEST_ROOT_PACKAGE, name = "ArchitectureDefinition", entry = entry, group = group, role = role, architectureTest = spec) {
        title = "アーキテクチャ定義の型"

        constants()
        impactScope()
    }

private val entry: KatachiDefinitionRoleConfig.Scope.() -> Unit = {
    name = "KatachiDefinition"
    diffWeight = null
    additional {
        title = "katachi 自身の定義"
        summary = "architecture { } で group ごとの拡張関数を呼ぶだけの入口。定義はここから読み始める"
        scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
        example("ProjectArchitecture.kt", "定義の入口")
    }
}

private val group: KatachiDefinitionRoleConfig.Scope.() -> Unit = {
    diffWeight = null
    additional {
        title = "group の定義"
        summary = "group 1つを宣言する拡張関数だけを持つ <Name>Group.kt。group の名前のディレクトリに置く"
        scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
        example("library/LibraryGroup.kt", "Library の group と、その子の group")
    }
}

private val role: KatachiDefinitionRoleConfig.Scope.() -> Unit = {
    diffWeight = null
    // What several roles share sits next to the entry; the Konsist rules in `konsist` are shared by every
    // layer's role; the metadata of this repository's own processors (`processor/<name>/`, CustomProcessors)
    // is written on roles; a role of another group is not one of those.
    content {
        not.`import`("me.tbsten.katachi.test.architecture.*.*.**")
            .except(
                "me.tbsten.katachi.test.architecture.konsist.*",
                "me.tbsten.katachi.test.architecture.architectureutil.*",
                "me.tbsten.katachi.test.architecture.processor.*.*",
            )
    }
    additional {
        title = "役割の定義"
        summary = "役割1つを宣言する拡張関数と、その役割だけが使う private な部品を持つ <Name>Role.kt。呼ぶ group のディレクトリに置く"
        scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
        example("library/core/api/DslRole.kt", "Dsl の役割と、その制約を組み立てる private な関数")
    }
}

// The one `*Spec.kt` of this module that is not a `Spec`: it runs the definition itself.
private val spec: KatachiDefinitionRoleConfig.Scope.() -> Unit = {
    name = "KatachiDefinitionSpec"
    fileName = "ProjectArchitectureSpec"
    additional {
        title = "katachi 自身の定義のスペック"
        summary = "この定義でリポジトリ全体が宣言しきれていることを確かめるスペック"
        scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
        example("ProjectArchitectureSpec.kt", "この定義でリポジトリ全体が宣言しきれていることを確かめる")
    }
}
