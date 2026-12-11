package me.tbsten.katachi.test.script

import me.tbsten.katachi.script.internal.CommandSpec
import me.tbsten.katachi.script.internal.OptionKind
import me.tbsten.katachi.script.internal.commandText

/** One subcommand of `katachi` and everything under it: an entry point, and a builder or a group of builders. */
internal class CommandFile(private val spec: CommandSpec) {
    private val group = "${pascal(spec.name)}CommandGroup"

    /** `katachi.add` / `katachi.guide("3-2")`, in [PACKAGE]: what a script types first. */
    fun renderEntry(): String {
        val imports = sortedSetOf<String>()
        val receiver = "Katachi"
        val katachi = "this"
        val body = if (spec.subcommands.isEmpty()) {
            imports += "$COMMAND_PACKAGE.${pascal(spec.name)}Command"
            imports += "me.tbsten.katachi.script.internal.CommandLine"
            entry(spec, spec.path, receiver = receiver, katachi = katachi, imports)
        } else {
            imports += "$COMMAND_PACKAGE.$group"
            doc(
                "The subcommands of `katachi ${spec.path.joinToString(" ")}`: ${sentence(spec.doc)}",
                "",
                "`katachi ${spec.path.joinToString(" ")}` is not a command of its own here: pick one of its subcommands.",
            ) + "public val $receiver.${identifier(spec.name)}: $group\n    get() = $group($katachi)\n"
        }
        return source(PACKAGE, imports, body)
    }

    /** The builders the entry point returns, in [COMMAND_PACKAGE]. */
    fun renderBuilders(): String {
        val imports = sortedSetOf(
            "me.tbsten.katachi.script.Katachi",
            "me.tbsten.katachi.script.internal.CommandLine",
            "me.tbsten.katachi.script.internal.commandText",
            "me.tbsten.katachi.script.internal.run",
        )
        val body = StringBuilder()
        if (spec.subcommands.isEmpty()) {
            body.append(renderBuilderClass(spec, spec.path, imports))
        } else {
            body.append(group(spec, group, imports))
            for (sub in spec.subcommands) {
                body.append("\n")
                body.append(renderBuilderClass(sub, spec.path + sub.name, imports))
            }
        }
        return source(COMMAND_PACKAGE, imports, body.toString())
    }

    private fun group(spec: CommandSpec, group: String, imports: MutableSet<String>): String = buildString {
        val first = spec.subcommands.first()
        val command = "katachi ${spec.path.joinToString(" ")}"
        val default = spec.defaultSubcommand?.let { " `$command` alone is the same as [$it]." }.orEmpty()
        append(
            doc(
                "The subcommands of `$command`: ${sentence(spec.doc)}",
                "",
                "Each one returns the builder of that subcommand.$default",
                "",
                "## Example 1: pick a subcommand",
                "",
                "```kt",
                "val command = Katachi().${entryChain(first, spec.path + first.name)}${optionChain(first)}",
                "println(command) // ${exampleLine(first, spec.path + first.name)}",
                "command.execute()",
                "```",
                "",
                "@see Katachi",
            ),
        )
        append("public class $group internal constructor(private val katachi: Katachi) {\n")
        for ((index, sub) in spec.subcommands.withIndex()) {
            if (index > 0) append("\n")
            append(entry(sub, spec.path + sub.name, receiver = null, katachi = "katachi", imports).indented())
        }
        append("}\n")
    }

    /** `katachi.doctor` / `katachi.guide("3-2")`: a property when every positional can be left out, a function when there are positionals. */
    private fun entry(spec: CommandSpec, path: List<String>, receiver: String?, katachi: String, imports: MutableSet<String>): String = buildString {
        val className = className(path)
        val start = startLine(spec, path, katachi)
        val declared = if (spec.options.any { it.required }) ", DeclarationSite.capture()" else ""
        val prefix = receiver?.let { "$it." }.orEmpty()
        val defaults = if (spec.options.any { it.katachiDefault != null }) ", starting from this [Katachi]'s defaults" else ""
        val summary = "Same as `katachi ${path.joinToString(" ")}` on the command line$defaults: ${sentence(spec.doc)}"
        if (spec.positionals.none { it.required }) {
            append(doc(summary))
            append("public val $prefix${identifier(spec.name)}: $className\n")
            append("    get() = $className($katachi, $start$declared)\n")
        }
        if (spec.positionals.isNotEmpty()) {
            if (spec.positionals.none { it.required }) append("\n")
            val usage = spec.positionals.mapIndexed { index, it -> it.usage(index) }.joinToString(" ")
            val params = spec.positionals.mapIndexed { index, it ->
                when {
                    it.variadic -> "vararg ${it.name}: String"
                    it.required || index == 0 -> "${it.name}: String"
                    else -> "${it.name}: String? = null"
                }
            }
            val single = spec.positionals.filterNot { it.variadic }.map { it.name }
            val variadic = spec.positionals.firstOrNull { it.variadic }?.name
            val list = if (params.any { it.endsWith("? = null") }) "listOfNotNull" else "listOf"
            val values = when {
                single.isEmpty() -> "$variadic.toList()"
                variadic == null -> "$list(${single.joinToString()})"
                else -> "$list(${single.joinToString()}) + $variadic"
            }
            // A top-level function needs an example of its own; a member is shown by its class's.
            val example = if (receiver == null) {
                emptyList()
            } else {
                listOf(
                    "## Example 1: pass the arguments",
                    "",
                    "```kt",
                    "val command = Katachi().${entryChain(spec, path)}",
                    "println(command) // ${commandText(path + examplePositionals(spec).orEmpty())}",
                    "```",
                    "",
                )
            }
            append(
                doc(
                    "Same as `katachi ${path.joinToString(" ")} $usage` on the command line$defaults: ${sentence(spec.doc)}",
                    "",
                    *example.toTypedArray(),
                    *spec.positionals.map { "@param ${it.name} ${it.doc}" }.toTypedArray(),
                ),
            )
            append("public fun $prefix${identifier(spec.name)}(${params.joinToString()}): $className =\n")
            append("    $className($katachi, $start.withPositionals($values)$declared)\n")
        }
        if (declared.isNotEmpty()) imports += "me.tbsten.katachi.dsl.DeclarationSite"
    }

    private fun startLine(spec: CommandSpec, path: List<String>, katachi: String): String = buildString {
        append("CommandLine(listOf(${path.joinToString { kotlinString(it) }}))")
        for (option in spec.options) {
            val default = option.katachiDefault ?: continue
            val value = when (option.kind) {
                is OptionKind.Choice -> "$katachi.${default.property}?.value"
                else -> "$katachi.${default.property}"
            }
            append(".withNonEmpty(${kotlinString(option.name)}, $value)")
        }
    }
}
