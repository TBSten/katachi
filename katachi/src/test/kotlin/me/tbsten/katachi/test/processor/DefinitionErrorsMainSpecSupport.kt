package me.tbsten.katachi.test.processor

import kotlin.reflect.KClass
import me.tbsten.katachi.dsl.files.KatachiFileSystem

fun Throwable.rootCause(): Throwable = generateSequence(this) { it.cause }.last()

fun lineOf(json: String, key: String): String = json.lineSequence().first { it.trim().startsWith("\"$key\":") }.trim()

internal class Variant(
    val name: String,
    val entryPoint: KClass<*>,
    val project: () -> KatachiFileSystem,
    val errors: List<String>,
    val writesDefinition: Boolean,
    /** Whether the `definition.json` it writes is a `WalkFailed` one (the environment is wrong). */
    val walkFailed: Boolean = false,
)
