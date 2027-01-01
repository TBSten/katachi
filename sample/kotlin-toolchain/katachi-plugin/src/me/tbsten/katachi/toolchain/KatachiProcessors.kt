package me.tbsten.katachi.toolchain

// The same keys, classes and default arguments the katachi Gradle plugin registers
// (`KatachiProcessors` in katachi-gradle-plugin).
internal val builtInProcessors: Map<String, String> = mapOf(
    "docs" to "me.tbsten.katachi.docs.GenerateDocumentation",
    "diff" to "me.tbsten.katachi.diff.DiffReport",
    "template" to "me.tbsten.katachi.template.GenerateCodeFromTemplate",
    "templates" to "me.tbsten.katachi.template.DescribeTemplates",
    "resolveRole" to "me.tbsten.katachi.resolve.ResolveRole",
    "internalTemplatesJson" to "me.tbsten.katachi.ide.internal.DescribeTemplatesJson",
    "internalDefinitionJson" to "me.tbsten.katachi.ide.internal.DescribeDefinition",
)

internal val builtInArgs: Map<String, Map<String, String>> = mapOf(
    "internalTemplatesJson" to mapOf("output" to "build/katachi/internalTemplatesJson/templateDescription.json"),
    "internalDefinitionJson" to mapOf("output" to "build/katachi/internalDefinitionJson/definition.json"),
)

internal const val DEFINITION_JSON_KEY: String = "internalDefinitionJson"
internal const val DEFINITION_ERRORS_PATH: String = "build/katachi/internalDefinitionJson/definition-errors.json"

private val processorKey = Regex("[A-Za-z0-9_-]+")
private val qualifiedName = Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+")

/**
 * Returns every processor of the module: the built-in ones, then the registered ones. A
 * registered key that names a built-in processor replaces it.
 *
 * @throws KatachiToolchainSettingsException when [architecture], a key or a class name is not
 *   something the generated entry point can hold.
 */
internal fun resolveProcessors(architecture: String, registered: Map<String, String>): Map<String, String> {
    val problems = buildList {
        if (!qualifiedName.matches(architecture)) {
            add("architecture: \"$architecture\" is not the fully qualified name of a top level val, such as com.example.projectArchitecture.")
        }
        for ((key, className) in registered) {
            if (!processorKey.matches(key)) add("processors: the key \"$key\" may hold only letters, digits, _ and -.")
            if (!qualifiedName.matches(className)) {
                add("processors.$key: \"$className\" is not a fully qualified class name, such as com.example.MyProcessor.")
            }
        }
    }
    if (problems.isNotEmpty()) throw KatachiToolchainSettingsException(problems)
    return builtInProcessors + registered
}
