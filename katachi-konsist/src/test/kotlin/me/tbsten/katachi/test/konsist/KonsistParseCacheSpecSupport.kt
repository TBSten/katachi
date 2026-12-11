@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import java.io.File
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konsist.KonsistScope
import me.tbsten.katachi.konsist.konsist

// The fixtures and runs that KonsistParseCacheSpec and KonsistParseCacheToggleSpec share.

/** `internal class Thing`. Same length as [PUBLIC_PADDED_KT], so a rewrite keeps the size. */
internal val INTERNAL_SAME_SIZE_KT: String = """
    package com.example

    internal class Thing
""".trimIndent() + "\n"

/** `public class Thing`, padded to the byte length of [INTERNAL_SAME_SIZE_KT]. */
internal val PUBLIC_PADDED_KT: String = """
    package com.example

    public   class Thing
""".trimIndent() + "\n"

/** One run of `FileConstraintCheck()` over [root], whose `src/` holds the files [declarations] name. */
internal fun runOver(
    root: File,
    declarations: List<String> = listOf("*.kt"),
    block: KonsistScope.() -> Unit,
): List<Violation> {
    val projectArchitecture = architecture {
        files = wholeTree()
        "domain".group {
            "UseCase".role {
                layout {
                    "gradlew".file()
                    "src" {
                        for (declaration in declarations) declaration.file()
                        "規約".konsist { block() }
                    }
                }
            }
        }
    }
    return projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
}

/** The parsed files one run's block was handed, in the order the scope lists them. */
internal fun parsedFilesOf(root: File, declarations: List<String> = listOf("*.kt")): List<KoFileDeclaration> {
    val seen = mutableListOf<KoFileDeclaration>()
    runOver(root, declarations) {
        files.must {
            seen += it
            true
        }
    }
    return seen
}

internal fun List<Violation>.rejectedPaths(): List<String> =
    filterIsInstance<UnsatisfiedFileConstraint>().map { it.path }
