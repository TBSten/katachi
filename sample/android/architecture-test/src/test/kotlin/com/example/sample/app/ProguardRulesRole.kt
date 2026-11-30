package com.example.sample.app

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.proguardRules() = "ProguardRules".role {
    title = "Proguard rules"
    summary = "proguard-rules.pro of :app, the rules the code shrinker reads"
    description = """
        The `proguard-rules.pro` at the root of `:app`. Its shape is decided by the Android
        build system, not by this project. There is only one per app, so it is named exactly
        and a second one is a violation.
    """.trimIndent()
    example("proguard-rules.pro", "The rules the shrinker reads")
    layout {
        "app" {
            "proguard-rules.pro".file()
        }
    }
}
