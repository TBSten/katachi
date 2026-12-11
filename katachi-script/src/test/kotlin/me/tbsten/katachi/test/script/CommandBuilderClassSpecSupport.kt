package me.tbsten.katachi.test.script

import me.tbsten.katachi.script.internal.CommandSpec
import me.tbsten.katachi.script.internal.OptionKind
import me.tbsten.katachi.script.internal.OptionSpec
import me.tbsten.katachi.script.internal.commandText

internal fun renderBuilderClass(spec: CommandSpec, path: List<String>, imports: MutableSet<String>): String = buildString {
    val className = className(path)
    val command = "katachi ${path.joinToString(" ")}"
    val required = spec.options.filter { it.required }
    if (required.isNotEmpty()) {
        imports += "me.tbsten.katachi.dsl.DeclarationSite"
        imports += "me.tbsten.katachi.script.internal.requireOption"
    }
    for (option in spec.options) {
        val kind = option.kind as? OptionKind.Choice ?: continue
        imports += "$OPTION_PACKAGE.${kind.type.typeName}"
    }
    val repeatable = spec.options.any { it.repeatable }
    val lines = mutableListOf(
        "The `$command` command: ${sentence(spec.doc)}",
        "",
    )
    if (spec.options.isEmpty() && spec.passthrough == null) {
        lines += "It takes no options, so building one is writing `$command` in a shell."
    } else {
        lines += "Building one is writing `$command ...` in a shell: the methods are named after the"
        lines += "options of `$command --help` and add the same ${if (spec.options.any { it.keyValue }) "`key=value`" else "flag"}. Each returns a new"
        lines += "command; calling one twice keeps the last value" + if (repeatable) ", except for the ones that take several values, which add to them." else "."
    }
    for (option in required) {
        lines += "`${option.name}` is required and is checked by [execute], not while the command is built."
    }
    val chain = "Katachi()." + entryChain(spec, path) + optionChain(spec)
    val line = exampleLine(spec, path)
    lines += listOf(
        "",
        "## Example 1: build the command, print it and run it",
        "",
        "```kt",
        "val command = $chain",
        "println(command) // $line",
        "command.execute()",
        "```",
        "",
        "The `execute()` above runs the same thing as this line in a shell:",
        "",
        "```sh",
        line,
        "```",
        "",
        "@see Katachi",
    )
    append(doc(*lines.toTypedArray()))
    val declared = if (required.isNotEmpty()) ",\n    private val declaredAt: DeclarationSite," else ","
    append("public class $className internal constructor(\n")
    append("    private val katachi: Katachi,\n")
    append("    private val line: CommandLine$declared\n")
    append(") : KatachiCommand {\n")
    val nextArgs = if (required.isNotEmpty()) "katachi, line, declaredAt" else "katachi, line"
    append("    private fun next(line: CommandLine) = $className($nextArgs)\n")
    for (option in spec.options) {
        append("\n")
        append(renderOptionMethod(option, className, command).indented())
    }
    spec.passthrough?.let { passthrough ->
        append("\n")
        append(
            doc(
                "Same as `$command -- <arguments>...` on the command line: ${sentence(passthrough.doc)} Calling it again adds more.",
                "",
                "@param arguments Such as `--info`.",
            ).indented(),
        )
        append(oneLiner("public fun ${identifier(passthrough.method)}(vararg arguments: String): $className", "next(line.plusPassthrough(arguments.toList()))").indented())
    }
    append("\n")
    append(
        doc(
            "Appends [arguments] as they are, for an option this builder has no method for yet:",
            "`arg(\"--new-option\", \"v\")` is `$command ... --new-option v` on the command line.",
            "",
            "@param arguments Such as `\"--new-option\", \"value\"`.",
        ).indented(),
    )
    append(oneLiner("public fun arg(vararg arguments: String): $className", "next(line.plus(arguments.toList()))").indented())
    append("\n")
    append("    override val arguments: List<String> get() = line.arguments\n\n")
    if (required.isEmpty()) {
        append("    override fun execute(): Int = katachi.run(arguments)\n\n")
    } else {
        append("    override fun execute(): Int {\n")
        for (option in required) append("        requireOption(line, ${kotlinString(option.name)}, declaredAt)\n")
        append("        return katachi.run(arguments)\n")
        append("    }\n\n")
    }
    append("    /** The command line as typed in a shell: `$line`. Values a shell would split are quoted. */\n")
    append("    override fun toString(): String = commandText(arguments)\n")
    append("}\n")
}

internal fun renderOptionMethod(option: OptionSpec, className: String, command: String): String = buildString {
    val summary = "Same as `$command ${option.usage()}` on the command line" +
        (if (option.repeatable) ", once for each value" else "") +
        (if (option.doc.isEmpty()) "." else ": ${sentence(option.doc)}") +
        (if (option.required) " Required." else "") +
        (if (option.repeatable) " Calling it again adds more." else "")
    val name = option.methodName()
    val kind = option.kind
    when {
        kind == OptionKind.Flag -> {
            append(doc(summary, "", "@param enabled False takes the option off again."))
            append(oneLiner("public fun $name(enabled: Boolean = true): $className", "next(line.withFlag(${kotlinString(option.name)}, enabled))"))
        }

        option.repeatable -> {
            append(doc(summary, "", "@param ${option.param} ${option.paramDoc.ifEmpty { "One or more values." }}"))
            append(oneLiner("public fun $name(vararg ${option.param}: String): $className", "next(line.withAppended(${kotlinString(option.name)}, ${option.param}.toList()))"))
        }

        else -> {
            val (type, value, paramDoc) = when (kind) {
                is OptionKind.Choice -> Triple(kind.type.typeName, "${option.param}.value", choiceParamDoc(kind.type))
                OptionKind.YesNo -> Triple("Boolean", "if (${option.param}) \"yes\" else \"no\"", "True for `yes`, false for `no`.")
                else -> Triple("String", option.param, option.paramDoc.ifEmpty { "The value." })
            }
            val set = if (option.keyValue) "withKeyValue" else "with"
            if (option.valueOptional) {
                append(doc("Same as `$command ${option.name}` on the command line, without a value: ${sentence(option.doc)}"))
                append(oneLiner("public fun $name(): $className", "next(line.with(${kotlinString(option.name)}, null))"))
                append("\n")
            }
            append(doc(summary, "", "@param ${option.param} $paramDoc"))
            append(oneLiner("public fun $name(${option.param}: $type): $className", "next(line.$set(${kotlinString(option.name)}, $value))"))
        }
    }
}
