package me.tbsten.katachi.test.script

import me.tbsten.katachi.script.internal.COMMAND_SPECS
import me.tbsten.katachi.script.internal.CommandSpec

/** The first line of every generated file; also how a stale one is told from a hand-written one. */
internal const val GENERATED_HEADER: String = "// Generated from COMMAND_SPECS (internal/CommandSpecs.kt) by CommandBuildersSpec. Do not edit by hand:"

internal val HEADER = """
    $GENERATED_HEADER
    // change the spec and run `./gradlew :katachi-script:test --tests '*CommandBuildersSpec' -Dkatachi.golden.update=true`.
""".trimIndent()

internal const val PACKAGE = "me.tbsten.katachi.script"

/** Where the builders go, so the API reference of [PACKAGE] lists only what a script types. */
internal const val COMMAND_PACKAGE = "$PACKAGE.command"

/** Where the value types of the options go; [PACKAGE] keeps their bare names (`kotest`, `ja`). */
internal const val OPTION_PACKAGE = "$PACKAGE.option"

/** The longest code line the generated files keep; a longer `fun ... = body` breaks after `=` as the IDE formatter does. */
internal const val MAX_LINE_LENGTH = 120

/**
 * The builder sources for [specs], by path under `me/tbsten/katachi/script/`: the entry point
 * (`katachi.add`) as `add.kt`, its builders as `command/AddCommand.kt`, each value type of an
 * option as `option/Lang.kt` and their bare names as `CommandValues.kt`.
 */
internal fun generateCommandBuilders(specs: List<CommandSpec> = COMMAND_SPECS): Map<String, String> {
    val files = linkedMapOf<String, String>()
    for (spec in specs) {
        val file = CommandFile(spec)
        files["${camel(spec.name)}.kt"] = file.renderEntry()
        files["command/${pascal(spec.name)}Command.kt"] = file.renderBuilders()
    }
    files += renderValues(specs)
    return files
}

/**
 * `$signature = $body` on one line, or broken after `=` when that line would be longer than [MAX_LINE_LENGTH]
 * inside a class body (four spaces in), as the IDE formatter would break it.
 */
internal fun oneLiner(signature: String, body: String): String {
    val line = "$signature = $body"
    return if (line.length + 4 > MAX_LINE_LENGTH) "$signature =\n    $body\n" else "$line\n"
}

/** A generated file: the header, [packageName], [imports] when there are any, and [body]. */
internal fun source(packageName: String, imports: Set<String>, body: String): String = buildString {
    append(HEADER).append("\n\n")
    append("package $packageName\n\n")
    if (imports.isNotEmpty()) {
        for (import in imports) append("import $import\n")
        append("\n")
    }
    append(body.trimEnd()).append("\n")
}

/** Indents every line but the empty ones, so the generated code has no trailing spaces. */
internal fun String.indented(): String = lines().joinToString("\n") { if (it.isEmpty()) it else "    $it" }

internal fun doc(vararg lines: String): String = buildString {
    append("/**\n")
    for (line in lines) append(if (line.isEmpty()) " *\n" else " * $line\n")
    append(" */\n")
}
