package me.tbsten.katachi.toolchain

internal const val PROCESSORS_VARIABLE: String = "KATACHI_PROCESSORS"
internal const val ARGS_VARIABLE: String = "KATACHI_ARGS"
internal const val ARG_VARIABLE_PREFIX: String = "KATACHI_ARG_"
internal const val PROJECT_ROOT_VARIABLE: String = "KATACHI_PROJECT_ROOT"

/**
 * One run of katachi's `main()`, worked out from the module's settings and the environment.
 *
 * `./kotlin do <command>` takes no arguments of its own, so what the Gradle plugin reads from
 * `--arg name=value` comes from the environment here:
 *
 * - `KATACHI_ARGS="template=Service name=Order"` -- `name=value` pairs separated by whitespace
 * - `KATACHI_ARG_name="a value with spaces"` -- one variable per argument
 * - `KATACHI_PROCESSORS=layout,docs` -- which processors `katachiProcessors` runs
 * - `KATACHI_PROJECT_ROOT=<directory>` -- becomes `-Dkatachi.projectRoot`
 *
 * @property keys the processors to run, in order.
 * @property programArguments what follows the main class on the command line.
 * @property jvmArguments what comes before the main class, apart from the classpath.
 */
internal data class ProcessorRun(
    val keys: List<String>,
    val programArguments: List<String>,
    val jvmArguments: List<String>,
)

/**
 * @param commandKeys the keys the command is fixed to (`docs` for `katachiDocs`), blank for
 *   `katachiProcessors`, which reads them from `KATACHI_PROCESSORS`.
 * @param processors every processor of the module, as [resolveProcessors] returns it.
 * @param configuredArgs `args` of the module's settings.
 * @throws KatachiToolchainSettingsException when no processor is selected, a selected key is
 *   not registered, or an argument in the environment is not `name=value`.
 */
internal fun planProcessorRun(
    commandKeys: String,
    processors: Map<String, String>,
    configuredArgs: Map<String, Map<String, String>>,
    environment: Map<String, String>,
): ProcessorRun {
    val selected = commandKeys.ifBlank { environment[PROCESSORS_VARIABLE].orEmpty() }
    val keys = selected.split(',').map(String::trim).filter(String::isNotEmpty).distinct()
    val problems = mutableListOf<String>()
    if (keys.isEmpty()) {
        problems += "$PROCESSORS_VARIABLE: name the processors to run, such as $PROCESSORS_VARIABLE=docs,templates. " +
            "Registered: ${processors.keys.sorted().joinToString(", ")}."
    }
    for (key in keys) {
        if (key !in processors) {
            problems += "\"$key\" is not a registered processor. Registered: ${processors.keys.sorted().joinToString(", ")}."
        }
    }
    val runArgs = runArgsOf(environment, problems)
    if (problems.isNotEmpty()) throw KatachiToolchainSettingsException(problems)

    val programArguments = buildList {
        add("--entry-point=$ENTRY_POINT_QUALIFIED_NAME")
        add("--processor=${keys.joinToString(",")}")
        // An argument of this run goes to every selected processor and wins over the settings.
        for ((name, value) in runArgs) add("--arg=$name=$value")
        for (key in keys) {
            val configured = builtInArgs[key].orEmpty() + configuredArgs[key].orEmpty()
            for ((name, value) in configured) {
                if (name !in runArgs) add("--arg-for=$key:$name=$value")
            }
        }
        if (DEFINITION_JSON_KEY in keys) add("--definition-errors=$DEFINITION_ERRORS_PATH")
    }
    val jvmArguments = buildList {
        environment[PROJECT_ROOT_VARIABLE]?.takeIf(String::isNotBlank)?.let { add("-Dkatachi.projectRoot=$it") }
    }
    return ProcessorRun(keys, programArguments, jvmArguments)
}

private fun runArgsOf(environment: Map<String, String>, problems: MutableList<String>): Map<String, String> {
    val args = LinkedHashMap<String, String>()
    for (token in environment[ARGS_VARIABLE].orEmpty().split(Regex("\\s+")).filter(String::isNotEmpty)) {
        val separator = token.indexOf('=')
        if (separator <= 0) {
            problems += "$ARGS_VARIABLE: \"$token\" is not name=value."
            continue
        }
        args[token.substring(0, separator)] = token.substring(separator + 1)
    }
    for ((variable, value) in environment.toSortedMap()) {
        if (!variable.startsWith(ARG_VARIABLE_PREFIX)) continue
        val name = variable.removePrefix(ARG_VARIABLE_PREFIX)
        if (name.isEmpty()) {
            problems += "$variable: write the argument's name after $ARG_VARIABLE_PREFIX, such as ${ARG_VARIABLE_PREFIX}template."
            continue
        }
        args[name] = value
    }
    return args
}
