@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi

internal val GET_USER_KT: String = """
    package com.example.core.domain

    internal class GetUser {
        operator fun invoke() = Unit
    }
""".trimIndent() + "\n"

internal val UTIL_STRINGS_KT: String = """
    package com.example.util

    internal class Strings
""".trimIndent() + "\n"

internal val UTIL_KSP_SYMBOLS_KT: String = """
    package com.example.util.ksp

    class Symbols
""".trimIndent() + "\n"
