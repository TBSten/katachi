package me.tbsten.katachi.dsl.internal

internal const val CAPTURE_TOKEN_START: Char = ''

internal const val CAPTURE_TOKEN_END: Char = ''

internal const val TRANSFORM_SEPARATOR: Char = '.'

internal val CAPTURE_TOKEN: Regex = Regex("$CAPTURE_TOKEN_START([^$CAPTURE_TOKEN_END]*)$CAPTURE_TOKEN_END")
