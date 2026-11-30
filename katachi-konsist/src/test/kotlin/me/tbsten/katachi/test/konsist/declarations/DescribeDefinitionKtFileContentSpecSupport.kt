@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import java.io.File
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.ide.internal.DescribeDefinition
import me.tbsten.katachi.konsist.declarations.KtFileContentScope
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.test.konsist.fixtureProject

val healthService = "$SERVICE_DIRECTORY/HealthService.kt" to kt("class HealthService\nfun stray() {}")

val userService = "$SERVICE_DIRECTORY/UserService.kt" to kt("object UserService")

val notes = "$SERVICE_DIRECTORY/notes.txt" to "not Kotlin"

/*
 * `DescribeDefinition` over a real `ktFileContent { }` and real files: the paths the definition
 * task has of its own, which the fake `ExplainByFileName` of `:katachi`'s golden does not walk --
 * the cut `files` handed to the constraint, the per-run memo and claim, the budget over `.kt`
 * files only, and a block that writes nothing.
 */

private const val SERVICE_DIRECTORY: String = "src/main/kotlin/com/example"

private fun kt(body: String): String = "package com.example\n\n" + body.trimIndent() + "\n"

/** One role whose directory holds `.kt` files and a `.txt` next to them, under one `ktFileContent { }`. */
internal fun serviceArchitecture(block: KtFileContentScope.() -> Unit): Architecture = architecture {
    files = wholeTree()
    "Service".role {
        layout {
            "gradlew".file()
            SERVICE_DIRECTORY {
                "*".ktFile()
                "*.txt".file()
                ktFileContent(block)
            }
        }
    }
}

/** A role per wildcard module, whose block covers the module's `build.gradle.kts` before its sources. */
internal fun moduleArchitecture(): Architecture = architecture {
    files = wholeTree()
    "Screen".role {
        layout {
            "gradlew".file()
            "feature/*" {
                "build.gradle.kts".file()
                mainSourceSet / kotlin / "*Screen".ktFile()
                ktFileContent { required(`class`, fileName) }
            }
        }
    }
}

/** What `DescribeDefinition` writes for [architecture] over [sources], with the arguments [args] given the output path. */
internal fun describedJson(
    architecture: Architecture,
    vararg sources: Pair<String, String>,
    args: (String) -> DescribeDefinition.Args = { DescribeDefinition.Args(output = it) },
): String = fixtureProject(*sources) { root ->
    val output = File(root, "out/definition.json")
    architecture.process(DescribeDefinition, args(output.path), RealFileSystem(root)).getOrThrow()
    output.readText()
}

/** Each explained declaration of [json] as `<kind> <name> <line> <verdict>`, in the order written. */
internal fun declarationsIn(json: String): List<String> =
    Regex(""""kind": "(\w+)",\s*"name": "([^"]*)",\s*"line": (\d+),\s*"verdict": "(\w+)"""")
        .findAll(json.substringAfter("\"fileDeclarations\": [", missingDelimiterValue = ""))
        .map { match ->
            val (kind, name, line, verdict) = match.destructured
            "$kind $name $line $verdict"
        }
        .toList()
