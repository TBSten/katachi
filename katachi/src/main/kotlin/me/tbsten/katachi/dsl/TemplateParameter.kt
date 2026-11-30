package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.internal.TemplateParameterBinder
import me.tbsten.katachi.dsl.internal.TemplateParameterType
import kotlin.reflect.KProperty

/**
 * A parameter of a [TemplateScope], bound to the property it is written through.
 *
 * Read it and an ordinary value of the type it was declared with comes back, so a template is
 * written in Kotlin's own string templates and nothing else. The value is whatever `--arg <name>=<value>` carried for the run
 * being generated, or the default it was declared with.
 *
 * ## Example 1: declare two parameters, one of them with a default
 * ```kt
 * "${capture("name")}UseCase.kt".file()
 *     .template {
 *         val name = captureValue("name")
 *         val implBody by stringParameter(default = """TODO("not implemented")""")
 *
 *         "// ${name}UseCase: $implBody"
 *     }
 * ```
 *
 * @see TemplateScope.stringParameter
 * @see TemplateScope.booleanParameter
 * @see TemplateScope.intParameter
 * @see TemplateScope.enumParameter
 */
@ExperimentalKatachiApi
public class TemplateParameter<out T> internal constructor(
    private val binder: TemplateParameterBinder,
    internal val type: TemplateParameterType<T>,
    internal val default: T?,
    internal val declaredAt: DeclarationSite,
) {
    internal var name: String? = null
        private set

    /**
     * Takes the property's name as the parameter's name, before the property exists.
     *
     * This is what makes `val name by stringParameter()` declare the parameter `name` even when
     * nothing ever reads it — the name is needed to tell a caller which `--arg` this template
     * accepts, and that question is asked before a single file is rendered.
     *
     * ## Example 1: a parameter nothing reads is still one this template accepts
     * ```kt
     * "${capture("name")}UseCase.kt".file()
     *     .template {
     *         @Suppress("UNUSED_VARIABLE")
     *         val packageName by stringParameter(default = "com.example")
     *         val name = captureValue("name")
     *
     *         "interface ${name}UseCase"
     *     }
     * ```
     */
    public operator fun provideDelegate(thisRef: Any?, property: KProperty<*>): TemplateParameter<T> {
        bindTo(property.name)
        return this
    }

    /**
     * The value bound for this run.
     *
     * Also binds the name, for the same reason [provideDelegate] does: whichever of the two the
     * compiler reaches first is the one that names the parameter.
     */
    public operator fun getValue(thisRef: Any?, property: KProperty<*>): T {
        bindTo(property.name)
        return binder.valueOf(this)
    }

    private fun bindTo(propertyName: String) {
        val current = name
        if (current == propertyName) return
        if (current != null) {
            throw KatachiTemplateParameterReusedException(
                firstName = current,
                secondName = propertyName,
                declaredWith = type.declaredWith,
                declaredAt = declaredAt,
            )
        }
        name = propertyName
        binder.bind(this)
    }

    // Reached only when a parameter is interpolated instead of the property it was written
    // through, which is the `val name = stringParameter()` mistake. Saying where it was declared
    // is what makes the file name that came out of it explainable.
    /** `TemplateParameter(<name>)`, or where it was declared while it has no name yet. */
    override fun toString(): String =
        name?.let { "TemplateParameter($it)" } ?: "TemplateParameter(unbound, $declaredAt)"
}
