@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation

/** The rejected paths of a run, in the order the report will print them. */
internal fun List<Violation>.konsistScopeRejectedPaths(): List<String> =
    filterIsInstance<UnsatisfiedFileConstraint>().map { it.path }

/** `User.id` on line 4 and `Order.id` on line 8. */
internal val MODELS_KT: String = """
    package com.example

    class User {
        val id: String = ""
    }

    class Order {
        val id: String = ""
    }
""".trimIndent() + "\n"

/** Two screens, each with a nested `State`. */
internal val SCREENS_KT: String = """
    package com.example

    class HomeScreen {
        class State
    }

    class DetailScreen {
        class State
    }
""".trimIndent() + "\n"

/** A class whose unnamed companion object declares `create`. */
internal val USER_WITH_COMPANION_KT: String = """
    package com.example

    class User {
        companion object {
            fun create(): User = User()
        }
    }
""".trimIndent() + "\n"

/** An import, a top-level function and a top-level property. */
internal val TOP_LEVEL_KT: String = """
    package com.example

    import com.example.other.Helper

    fun helper(): Helper? = null

    val counter: Int = 0
""".trimIndent() + "\n"
