package me.tbsten.katachi.test.architecture.architectureutil

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.MetadataKey
import me.tbsten.katachi.dsl.MetadataScope
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.dsl.metadata

val ScopeOfImpactComponents: MetadataKey<List<ScopeOfImpactComponent>> = metadata()

var MetadataScope.scopeOfImpactComponents: List<ScopeOfImpactComponent>? by ScopeOfImpactComponents

enum class ScopeOfImpactComponent {
    CoreDsl,
    CoreCheck,
    CoreProcessorApi,
    CoreIdeLink,
    CoreKatachiDocs,
    CoreKatachiTemplate,
    CoreKatachiDiff,
    CoreKatachiResolveRole,
    Konsist,
    Konture,
    Json,
    Yaml,
    Xml,
    Markdown,
    CliAndScript,
    GradlePlugin,
    IdePluginTemplateGeneration,
    IdePluginEditorGutter,
    IdePluginEditorViolation,
    IdePluginEditorNotification,
    IdePluginEditorDefinition,
    IdePluginScript,
    IdePluginMcp,
    IdePluginCommon,
    AgentSkill,
    Actions,
    Docs,
    Sample,
    CiAndDevSupport,
}

fun Architecture.impactComponentsOf(role: Role): Set<ScopeOfImpactComponent> {
    val fromGroups = allGroups
        .asSequence()
        .filter { role.groupPath.take(it.path.size) == it.path }
        .flatMap { it[ScopeOfImpactComponents].orEmpty() }
    return (fromGroups + role[ScopeOfImpactComponents].orEmpty()).toSet()
}
