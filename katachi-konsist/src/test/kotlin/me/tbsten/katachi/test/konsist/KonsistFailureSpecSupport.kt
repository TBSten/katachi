@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi

/** Matches `check/internal/ViolationReport.kt`'s own indent, so the shouldContain lines above read literally. */
internal const val STEP: String = "  "
