package me.tbsten.katachi.script.internal

/**
 * Reads [args] by [spec]. Stops on an unknown option, a missing value or a value outside a choice,
 * with the kit's wording (`<command>: 知らないオプションです`, `--x に値がありません`).
 * A required option is not checked here: each command says how to give it, with an example.
 */
internal fun parseArgs(spec: CommandSpec, args: List<String>): ParsedArgs {
    if (spec.subcommands.isNotEmpty()) {
        val first = args.firstOrNull()
        val picked = spec.subcommands.firstOrNull { it.name == first }
        val sub = picked
            ?: spec.defaultSubcommand?.takeIf { first == null || first.startsWith("-") }?.let { name -> spec.subcommands.first { it.name == name } }
            ?: run {
                val names = spec.subcommands.joinToString(" / ") { it.name }
                dieUsage(Messages.CommandSpecs.subcommandsGot(spec.name, names, first.orEmpty()))
            }
        val inner = parseArgs(CommandSpec(spec.name, sub.options, sub.positionals, passthrough = sub.passthrough), if (picked != null) args.drop(1) else args)
        return inner.withSubcommand(sub.name)
    }
    val values = LinkedHashMap<String, String>()
    val flags = LinkedHashSet<String>()
    val positionals = mutableListOf<String>()
    var passthrough = emptyList<String>()
    var index = 0
    while (index < args.size) {
        val typed = args[index]
        if (typed == "--" && spec.passthrough != null) {
            passthrough = args.drop(index + 1)
            break
        }
        if (!typed.startsWith("-") || typed == "-") {
            positionals += typed
            index++
            continue
        }
        // `--option=value` is `--option value`; only for an option that takes a value, so `--force=x` stays an unknown option.
        val equals = typed.indexOf('=')
        val inlineName = if (typed.startsWith("--") && equals > 2) typed.substring(0, equals) else null
        val inline = inlineName?.takeIf { spec.option(it)?.kind != null && spec.option(it)?.kind != OptionKind.Flag }
        val arg = inline ?: typed
        val inlineValue = inline?.let { typed.substring(equals + 1) }
        val option = spec.option(arg) ?: if (spec.passthrough != null) {
            dieUsage(Messages.CommandSpecs.unknownOptionPutArguments(spec.name, typed))
        } else {
            dieUsage(Messages.CommandSpecs.unknownOption(spec.name, typed))
        }
        val step = if (inlineValue != null) 1 else 2
        when (val kind = option.kind) {
            OptionKind.Flag -> {
                flags += arg
                index++
            }

            is OptionKind.Choice -> {
                val next = inlineValue ?: args.getOrNull(index + 1)
                if (inlineValue == null && option.valueOptional && (next == null || next !in kind.values)) {
                    flags += arg
                    index++
                    continue
                }
                val value = needValue(arg, next)
                if (value !in kind.values) {
                    dieUsage(Messages.CommandSpecs.valueMustBe(arg, Messages.CommandSpecs.oneOf(kind.values), value))
                }
                putOnce(values, arg, value, spec.name)
                index += step
            }

            OptionKind.Text, OptionKind.Path, OptionKind.YesNo -> {
                // `--katachi --dry-run` forgot the value: taking the next option as it would quietly drop that option.
                putOnce(values, arg, needValue(arg, inlineValue ?: args.getOrNull(index + 1)?.takeIf { spec.option(it) == null }), spec.name)
                index += step
            }
        }
    }
    return ParsedArgs(null, values, flags, positionals, passthrough)
}

/** The same option twice with different values: which one counts is a guess, so say so instead of keeping the last. */
private fun putOnce(values: MutableMap<String, String>, option: String, value: String, specName: String) {
    val earlier = values[option]
    if (earlier != null && earlier != value) {
        dieUsage(Messages.CommandSpecs.optionGivenTwice(specName, option, earlier, value))
    }
    values[option] = value
}
