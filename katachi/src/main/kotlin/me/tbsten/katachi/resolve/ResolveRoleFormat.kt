package me.tbsten.katachi.resolve

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi

/**
 * The output format of [ResolveRole]: the printed answer only, or the same answer as JSON in a file as well.
 *
 * The JSON form is for a script, a hook or an AI agent. Under Gradle the printed lines are mixed
 * with the build's own, so the JSON goes to a file a reader can open. A file that cannot be
 * written fails with [KatachiResolveRoleIoException].
 *
 * ## Example 1: write the JSON
 * ```kt
 * ResolveRole.Args(
 *     path = listOf("feature/home/src/main/kotlin/HomeScreen.kt"),
 *     format = ResolveRoleFormat.Json,
 * )
 * ```
 *
 * @see ResolveRole
 */
@ExperimentalKatachiApi
@Serializable
public enum class ResolveRoleFormat {
    /** Print the answer, and write nothing. */
    @SerialName("text")
    Text,

    /** Print the answer, and write it as JSON to `output` as well. */
    @SerialName("json")
    Json,
}
