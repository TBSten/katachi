package me.tbsten.katachi.test.script

import me.tbsten.katachi.script.internal.ChoiceType
import me.tbsten.katachi.script.internal.OptionKind
import me.tbsten.katachi.script.internal.OptionSpec
import me.tbsten.katachi.script.internal.PositionalSpec

// region names

internal val HARD_KEYWORDS = setOf(
    "as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in", "interface", "is", "null",
    "object", "package", "return", "super", "this", "throw", "true", "try", "typealias", "typeof", "val", "var", "when", "while",
)

internal val PLAIN_IDENTIFIER = Regex("[A-Za-z_][A-Za-z0-9_]*")

/** A Kotlin name as the command line spells it: `` `test-framework` ``, `` `package` ``, `lang`. */
internal fun identifier(name: String): String =
    if (name.matches(PLAIN_IDENTIFIER) && name !in HARD_KEYWORDS) name else "`$name`"

internal fun words(name: String): List<String> = name.split('-', '_').filter { it.isNotEmpty() }

internal fun pascal(name: String): String = words(name).joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }

internal fun camel(name: String): String = pascal(name).replaceFirstChar(Char::lowercaseChar)

internal fun OptionSpec.methodName(): String = identifier(name.removePrefix("--"))

internal fun ChoiceType.constant(value: String): String = "$typeName.${pascal(value)}"

/** How a script writes [value]: the bare name when there is one, otherwise `Type.Constant`. */
internal fun ChoiceType.reference(value: String): String = if (bareNames) camel(value) else constant(value)

internal fun kotlinString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$") + "\""

// endregion

// region usage text

internal fun OptionSpec.usage(): String {
    val values = when (val kind = kind) {
        OptionKind.Flag -> null
        OptionKind.Text, OptionKind.Path -> "<$param>"
        OptionKind.YesNo -> "<yes|no>"
        is OptionKind.Choice -> "<${kind.values.joinToString("|")}>"
    }
    return when {
        values == null -> name
        keyValue -> "$name=$values"
        valueOptional -> "$name [$values]"
        else -> "$name $values"
    }
}

internal fun PositionalSpec.usage(index: Int): String = when {
    variadic -> "<$name>..."
    required || index == 0 -> "<$name>"
    else -> "[<$name>]"
}

internal fun choiceParamDoc(type: ChoiceType): String {
    val references = type.values.map { "[${type.reference(it.value)}]" }
    return when (references.size) {
        1 -> references.single()
        else -> references.dropLast(1).joinToString(", ") + " or " + references.last()
    } + "."
}

internal fun sentence(text: String): String = if (text.isEmpty() || text.endsWith(".")) text else "$text."

// endregion

/** The builder class of a command: `ScaffoldCommand` for `katachi scaffold`. */
internal fun className(path: List<String>): String = "${pascal(path.joinToString("-"))}Command"
