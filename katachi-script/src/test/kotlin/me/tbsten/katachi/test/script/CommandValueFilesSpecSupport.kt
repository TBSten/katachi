package me.tbsten.katachi.test.script

import me.tbsten.katachi.script.internal.ChoiceType
import me.tbsten.katachi.script.internal.CommandSpec
import me.tbsten.katachi.script.internal.OptionKind

// region values

/** `option/<Type>.kt` for each value type of an option, and `CommandValues.kt` with the bare names. */
internal fun renderValues(specs: List<CommandSpec>): Map<String, String> {
    val uses = linkedMapOf<String, Pair<ChoiceType, String>>()
    fun visit(spec: CommandSpec, path: List<String>) {
        for (option in spec.options) {
            val kind = option.kind as? OptionKind.Choice ?: continue
            if (kind.type.typeName in uses) continue
            val sample = option.sample?.takeIf { it in kind.values } ?: kind.values.first()
            val chain = "katachi." + entryChain(spec, path) + ".${option.methodName()}(${kind.type.reference(sample)})"
            uses[kind.type.typeName] = kind.type to chain
        }
        spec.subcommands.forEach { visit(it, path + it.name) }
    }
    specs.forEach { visit(it, it.path) }

    val files = linkedMapOf<String, String>()
    for ((type, chain) in uses.values) {
        val sample = Regex("""\((\w+)\)$""").find(chain)?.groupValues?.get(1)
        val lines = mutableListOf("${sentence(type.doc)}", "")
        val imports = sortedSetOf<String>()
        if (type.bareNames) {
            val names = type.values.map { "[${camel(it.value)}]" }
            imports += type.values.map { "$PACKAGE.${camel(it.value)}" }
            lines += "The top-level ${names.dropLast(1).joinToString(", ")} and ${names.last()} are the same values, so a script can write them bare."
            lines += ""
        }
        lines += "## Example 1: pass one to the command"
        lines += ""
        lines += "```kt"
        lines += chain
        if (type.bareNames && sample != null) {
            val value = type.values.first { camel(it.value) == sample }.value
            lines += chain.replace("($sample)", "(${type.constant(value)})") + " // the same"
        }
        lines += "```"
        lines += ""
        lines += "@property value How the command line spells it."
        val body = StringBuilder()
        body.append(doc(*lines.toTypedArray()))
        body.append("public enum class ${type.typeName}(public val value: String) {\n")
        for ((index, value) in type.values.withIndex()) {
            if (index > 0) body.append("\n")
            body.append("    /** ${value.doc} (`${value.value}`). */\n")
            body.append("    ${pascal(value.value)}(${kotlinString(value.value)}),\n")
        }
        body.append("}\n")
        files["option/${type.typeName}.kt"] = source(OPTION_PACKAGE, imports, body.toString())
    }

    val bare = uses.values.map { it.first }.filter { it.bareNames }
    val body = StringBuilder()
    for (type in bare) {
        for (value in type.values) {
            body.append("/** [${type.constant(value.value)}], to write `${camel(value.value)}` bare. */\n")
            body.append("public val ${camel(value.value)}: ${type.typeName} = ${type.constant(value.value)}\n\n")
        }
    }
    files["CommandValues.kt"] = source(PACKAGE, bare.map { "$OPTION_PACKAGE.${it.typeName}" }.toSortedSet(), body.toString())
    return files
}

// endregion
