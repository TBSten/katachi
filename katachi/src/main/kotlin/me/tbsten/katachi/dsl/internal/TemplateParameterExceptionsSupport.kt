package me.tbsten.katachi.dsl.internal

internal fun articleFor(word: String): String = if (word.first() in "aeiou") "an" else "a"
