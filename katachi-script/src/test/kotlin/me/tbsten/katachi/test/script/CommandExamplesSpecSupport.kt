package me.tbsten.katachi.test.script

import me.tbsten.katachi.script.internal.CommandSpec
import me.tbsten.katachi.script.internal.OptionKind
import me.tbsten.katachi.script.internal.commandText

// region examples

/** `data.get("check-list", "meta.moduleDir")`: how the example reaches the builder, after `Katachi().` and the group. */
internal fun entryChain(spec: CommandSpec, path: List<String>): String {
    val groups = path.dropLast(1).joinToString("") { "${identifier(it)}." }
    val name = identifier(spec.name)
    val positionals = examplePositionals(spec)
    return if (positionals == null) "$groups$name" else "$groups$name(${positionals.joinToString { kotlinString(it) }})"
}

/** The sample positionals, or null when the command takes none and the example uses the property. */
internal fun examplePositionals(spec: CommandSpec): List<String>? =
    if (spec.positionals.isEmpty()) null else spec.positionals.map { it.sample }

internal fun optionChain(spec: CommandSpec): String = spec.options.filter { it.sample != null }.joinToString("") { option ->
    val sample = option.sample!!
    val argument = when (val kind = option.kind) {
        OptionKind.Flag -> ""
        OptionKind.YesNo -> (sample == "yes").toString()
        is OptionKind.Choice -> kind.type.reference(sample)
        OptionKind.Text, OptionKind.Path -> kotlinString(sample)
    }
    ".${option.methodName()}($argument)"
}

internal fun exampleArguments(spec: CommandSpec, path: List<String>): List<String> {
    val options = spec.options.filter { it.sample != null }.flatMap { option ->
        val sample = option.sample!!
        when {
            option.kind == OptionKind.Flag -> listOf(option.name)
            option.keyValue -> listOf("${option.name}=$sample")
            else -> listOf(option.name, sample)
        }
    }
    return path + examplePositionals(spec).orEmpty() + options
}

internal fun exampleLine(spec: CommandSpec, path: List<String>): String = commandText(exampleArguments(spec, path))

// endregion
