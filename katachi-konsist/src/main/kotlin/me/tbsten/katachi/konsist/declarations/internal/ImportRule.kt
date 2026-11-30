package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.dsl.DeclarationSite

internal class ImportRule(
    val path: NameRule,
    val prohibited: Boolean,
    val except: List<NameRule>,
    val declaredAt: DeclarationSite,
) {
    override fun toString(): String = "ImportRule(${renderImport(this)})"
}

internal sealed interface PackageTarget {
    class Pattern(val rule: NameRule) : PackageTarget

    data object MatchingDirectory : PackageTarget
}

internal class PackageRule(
    val target: PackageTarget,
    val prohibited: Boolean,
    val except: List<NameRule>,
    val declaredAt: DeclarationSite,
) {
    override fun toString(): String = "PackageRule(${renderPackage(this)})"
}

internal class FileRules(
    val packages: List<PackageRule>,
    val imports: List<ImportRule>,
    val declarations: DeclarationListRules,
    val declaredAt: DeclarationSite,
    val fileAnnotations: List<FileAnnotationRule> = emptyList(),
    val actuals: List<ActualsRule> = emptyList(),
) {
    val isEmpty: Boolean
        get() = packages.isEmpty() && imports.isEmpty() && declarations.entries.isEmpty() && fileAnnotations.isEmpty() && actuals.isEmpty()
}
