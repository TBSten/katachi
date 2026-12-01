package me.tbsten.katachi.template.internal

// Windows reserves these in every directory whatever the extension (con.txt opens the console).
internal val WINDOWS_RESERVED_NAMES: Set<String> =
    setOf("CON", "PRN", "AUX", "NUL") + (1..9).flatMap { listOf("COM$it", "LPT$it") }
