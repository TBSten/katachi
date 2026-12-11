package me.tbsten.katachi.konture.internal

import me.tbsten.katachi.konture.KatachiKontureDefaultGraphException

internal fun refuse(spelling: String): Nothing =
    throw KatachiKontureDefaultGraphException(spelling = spelling, cause = null)

// The deprecation messages, one per family. `const` so that the annotations of the shadows stay one line each.
internal const val ARCHITECTURE_MESSAGE: String =
    "architecture { } runs against Konture's default graph, which katachi does not build, and throws its " +
        "violations as prose. Write files { } / classes { } / functions { } / properties { } directly in the " +
        "konture { } block."
internal const val RULE_MESSAGE: String =
    "rule(id) { } binds its rules to Konture's default graph, which katachi does not build, and its id and " +
        "severity never reach katachi's report. Write files { } / classes { } / functions { } / properties { } " +
        "directly in the konture { } block; the constraint's name is what the report shows."
internal const val RULE_SET_MESSAGE: String =
    "architectureRules { } builds a RuleSet whose check() runs against Konture's default graph, which katachi " +
        "does not build. Write files { } / classes { } / functions { } / properties { } directly in the " +
        "konture { } block."
internal const val FILES_MESSAGE: String =
    "Konture.files reads Konture's default graph, which katachi does not build. Use files { }."
internal const val CLASSES_MESSAGE: String =
    "Konture.classes reads Konture's default graph, which katachi does not build. Use classes { }."
internal const val FUNCTIONS_MESSAGE: String =
    "Konture.functions reads Konture's default graph, which katachi does not build. Use functions { }."
internal const val PROPERTIES_MESSAGE: String =
    "Konture.properties reads Konture's default graph, which katachi does not build. Use properties { }."
internal const val MODULE_GRAPH_MESSAGE: String =
    "Module graph rules need Konture's Gradle plugin and build graph, which katachi does not provide. " +
        "Use Konture directly in a test module of its own."
