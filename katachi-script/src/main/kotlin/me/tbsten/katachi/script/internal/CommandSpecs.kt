package me.tbsten.katachi.script.internal

// Every subcommand's options, written once as values. The command line is parsed from them
// (parseArgs), and the typed builders scripts use (`katachi.scaffold.`package`(...)`) are generated
// from them by CommandBuildersSpec: edit a spec here, then rewrite the builders with
// `./gradlew :katachi-script:test --tests '*CommandBuildersSpec' -Dkatachi.golden.update=true`.
// The --help text stays hand-written prose; a test checks that it names every option here.

internal sealed interface OptionKind {
    /** Takes no value (`--force`). */
    data object Flag : OptionKind

    /** Takes any text (`--package com.example`). */
    data object Text : OptionKind

    /** Takes a path, relative to the current directory (`--workdir .local/install-katachi`). */
    data object Path : OptionKind

    /** Takes `yes` or `no` (`nestedGroups=yes`); a script passes a Boolean. */
    data object YesNo : OptionKind

    /** Takes one of the values of [type] (`--test-framework kotest`). */
    data class Choice(val type: ChoiceType) : OptionKind {
        val values: List<String> get() = type.values.map { it.value }
    }
}

/**
 * A set of values some options take. Options taking the same values (scaffold `--test-framework`,
 * preferences `testFramework`) share one, so a script uses one enum named [typeName] for both.
 */
internal class ChoiceType(
    val typeName: String,
    /** What the values pick, for the enum's KDoc: `The language ... records`. */
    val doc: String,
    val values: List<ChoiceValue>,
    /** Whether scripts get top-level values to write bare (`kotest`); off when a name would clash (`katachi`). */
    val bareNames: Boolean = true,
)

internal class ChoiceValue(val value: String, val doc: String)

/** Which [me.tbsten.katachi.script.Katachi] default an option starts from. */
internal enum class KatachiDefault(val property: String) {
    Package("defaultPackage"),
    Version("katachiVersion"),
    ModuleDir("moduleDir"),
    Lang("lang"),
}

internal class OptionSpec(
    /** As typed: `--test-framework`, or `nestedGroups` for a [keyValue] option. */
    val name: String,
    val kind: OptionKind,
    /** What the option does, after `Same as ... on the command line:` in the builder's KDoc. */
    val doc: String = "",
    /** The builder method's parameter name, and its `@param` text. */
    val param: String = "value",
    val paramDoc: String = "",
    /** The value the generated KDoc example passes; the example leaves the option out when null. Any text for a [OptionKind.Flag]. */
    val sample: String? = null,
    val required: Boolean = false,
    /** For a [OptionKind.Choice]: the value may be left out (`docs --api` and `docs --api katachi`). */
    val valueOptional: Boolean = false,
    /** May be given more than once, each adding a value (`add question --options a --options b`). */
    val repeatable: Boolean = false,
    /** Written `name=value` instead of `--name value` (`set nestedGroups=yes`). */
    val keyValue: Boolean = false,
    val katachiDefault: KatachiDefault? = null,
)

/** One positional argument: exactly one when [required], at most one otherwise; any number (at least one when [required]) when [variadic]. */
internal class PositionalSpec(
    val name: String,
    /** The `@param` text of the builder. */
    val doc: String = "",
    /** The value the generated KDoc example passes. */
    val sample: String = "",
    val required: Boolean = true,
    val variadic: Boolean = false,
)

/** Everything after `--` is handed on untouched (`run -- --info`); [method] is the builder method that adds to it. */
internal class PassthroughSpec(val method: String, val doc: String)

internal class CommandSpec(
    val name: String,
    val options: List<OptionSpec> = emptyList(),
    val positionals: List<PositionalSpec> = emptyList(),
    /** `data get` / `data set`: the first argument picks one of these, which then reads the rest. */
    val subcommands: List<CommandSpec> = emptyList(),
    /** The subcommand used when the first argument is missing or an option (`answers --target report` is `answers show`). */
    val defaultSubcommand: String? = null,
    val passthrough: PassthroughSpec? = null,
    /** What the command does, for the builder's KDoc: `runs the verification module's tests and ...`. */
    val doc: String = "",
) {
    fun option(name: String): OptionSpec? = options.firstOrNull { it.name == name }

    /** As typed after `katachi`: `["doctor"]`. */
    val path: List<String> get() = listOf(name)
}

/** What `scaffold --test-framework` and `preferences.testFramework` take: junit5, kotest and kotest-<style>. */
internal val TEST_FRAMEWORKS: List<String> = TEST_FRAMEWORK_TYPE.values.map { it.value }
