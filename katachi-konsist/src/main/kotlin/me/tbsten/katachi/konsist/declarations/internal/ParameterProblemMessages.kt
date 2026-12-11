package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.dsl.DeclarationSite

// The messages of a parameter that is not written as "name: Type" (see LineProblemMessages.kt).

internal fun parameterWithoutNameMessage(line: String, at: DeclarationSite, parameter: String?): Triple<String, String, String> {
    val written = parameter.orEmpty()
    val type = written.substringAfter(':').trim()
    return when {
        written.isBlank() -> Triple(
            "Line \"$line\" at $at has a blank parameter.",
            PARAMETER_FORM,
            "Write it as \"name: Type\", such as \"name: String\", or remove it.",
        )
        // Without a ':' the text may have been meant as the name or as the type, so both are shown.
        ':' !in written -> Triple(
            "Parameter \"$written\" of line \"$line\" at $at is not written as \"name: Type\".",
            PARAMETER_FORM,
            "Write \"$written: Type\" if \"$written\" is the name, or \"name: $written\" if it is the type; " +
                "\"*: $written\" accepts any name.",
        )
        else -> Triple(
            "Parameter \"$written\" of line \"$line\" at $at has no name before its ':'.",
            PARAMETER_FORM,
            "Write \"name: $type\" with the parameter's name, or \"*: $type\" to accept any name.",
        )
    }
}

internal fun parameterWithoutDefaultValueMessage(line: String, at: DeclarationSite, parameter: String?): Triple<String, String, String> {
    val head = parameter.orEmpty().substringBefore('=').trim()
    return Triple(
        "Parameter \"$parameter\" of line \"$line\" at $at has nothing after its '='.",
        PARAMETER_FORM,
        "Write \"$head = *\" to ask for any default value, or leave out the '=' to ask nothing about it.",
    )
}

internal fun parameterWithoutTypeMessage(line: String, at: DeclarationSite, parameter: String?): Triple<String, String, String> {
    val name = parameter.orEmpty().substringBefore(':').trim()
    return Triple(
        "Parameter \"$parameter\" of line \"$line\" at $at has no type after its ':'.",
        PARAMETER_FORM,
        "Write \"$name: String\" with the parameter's type, or \"$name: *\" to accept any type.",
    )
}

private const val PARAMETER_FORM: String =
    "A parameter is written the way Kotlin writes it, \"name: Type\": a name pattern and a type pattern, split at the first ':'."
