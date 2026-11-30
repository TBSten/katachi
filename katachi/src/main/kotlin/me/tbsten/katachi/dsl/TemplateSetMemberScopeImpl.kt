package me.tbsten.katachi.dsl

import me.tbsten.katachi.dsl.KatachiInvalidTemplateSetException.Problem
import me.tbsten.katachi.dsl.internal.captureDeclarationSite

internal class TemplateSetMemberScopeImpl(
    private val templateSet: String,
    override val isPreview: Boolean,
) : TemplateSetMemberScope {
    private val args = linkedMapOf<String, String>()
    private val sites = mutableMapOf<String, DeclarationSite>()

    override fun arg(name: String, value: String) {
        val site = captureDeclarationSite()
        val first = sites[name]
        if (first != null) {
            throw KatachiInvalidTemplateSetException(
                templateSet = templateSet,
                problem = Problem.DuplicateArg,
                name = name,
                declaredAt = site,
                firstDeclaredAt = first,
            )
        }
        sites[name] = site
        args[name] = value
    }

    override fun arg(name: String, value: Boolean) = arg(name, value.toString())

    override fun arg(name: String, value: Int) = arg(name, value.toString())

    override fun arg(name: String, value: Enum<*>) = arg(name, value.name)

    fun args(): Map<String, String> = args.toMap()
}
