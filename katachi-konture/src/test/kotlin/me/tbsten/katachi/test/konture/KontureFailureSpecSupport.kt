@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.github.baole.konture.ProjectGraph
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.konture.internal.KontureDeclarationNames

/** Names read from a graph that holds no file, so a class is named after its simple name. */
internal val NO_GRAPH_NAMES: KontureDeclarationNames = KontureDeclarationNames(ProjectGraph(builds = emptyMap()))

/** Matches `check/internal/ViolationReport.kt`'s own indent, so the shouldContain lines above read literally. */
internal const val STEP: String = "  "

/** A file of top-level declarations only: nothing a `classes { }` rule can select. */
internal val TOP_LEVEL_ONLY_KT: String = """
    package com.example

    fun topLevel() = Unit
""".trimIndent() + "\n"
