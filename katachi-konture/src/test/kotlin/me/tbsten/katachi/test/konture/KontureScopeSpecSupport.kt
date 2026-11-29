@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konture

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation

/** The rejected paths of a run, in the order the report will print them. */
internal fun List<Violation>.rejectedPaths(): List<String> =
    filterIsInstance<UnsatisfiedFileConstraint>().map { it.path }

/** `path:declaration:line` of every rejection, in report order. */
internal fun List<Violation>.rejectedSites(): List<String> =
    filterIsInstance<UnsatisfiedFileConstraint>().map { "${it.path}:${it.declaration}:${it.line}" }

/** A public class whose violations the reader has already suppressed in the source. */
internal val SUPPRESSED_KT: String = """
    package com.example

    @Suppress("konture:classes.rule")
    class Suppressed
""".trimIndent() + "\n"

/** Two screens on lines 3 and 9, each with a nested `State` (lines 4 and 10) whose `render` is on lines 5 and 11. */
internal val SCREENS_KT: String = """
    package com.example

    class HomeScreen {
        class State {
            fun render() = Unit
        }
    }

    class DetailScreen {
        class State {
            fun render() = Unit
        }
    }
""".trimIndent() + "\n"

/** A class whose unnamed companion object declares `create` on line 5. */
internal val USER_WITH_COMPANION_KT: String = """
    package com.example

    class User {
        companion object {
            fun create(): User = User()
        }
    }
""".trimIndent() + "\n"

/** A top-level function on line 3 and a top-level `var` on line 5. */
internal val KONTURE_SCOPE_TOP_LEVEL_KT: String = """
    package com.example

    fun helper() = Unit

    var counter: Int = 0
""".trimIndent() + "\n"

/** A file with no `package` line: a class on line 1, its `var id` on line 2 and `save` on line 3. */
internal val DEFAULT_PACKAGE_KT: String = """
    class User {
        var id: String = ""
        fun save() = Unit
    }
""".trimIndent() + "\n"
