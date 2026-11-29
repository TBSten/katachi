package me.tbsten.katachi.test.konsist

/** The single file `com.lemonappdev.konsist.api.verify` compiles to. */
internal const val VERIFY_CLASS_NAME: String =
    "com.lemonappdev.konsist.api.verify.KoDeclarationAndProviderAssertKt"

internal val SERVICE_KT: String = """
    package com.example

    internal class Service {
        fun run() = Unit
    }
""".trimIndent() + "\n"

internal val REPOSITORY_KT: String = """
    package com.example

    class Repository
""".trimIndent() + "\n"

internal val MAIN_KT: String = """
    package com.example

    class Main
""".trimIndent() + "\n"

internal val GENERATED_KT: String = """
    package generated

    class Generated
""".trimIndent() + "\n"
