package me.tbsten.katachi.docs

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi

/**
 * Whether [GenerateDocumentation] writes its pages or compares them.
 *
 * Both build exactly the same pages, so a check never disagrees with what a write produces.
 *
 * ## Example 1: pick the ending from the command line
 * ```kt
 * import me.tbsten.katachi.docs.DocumentationMode
 * import me.tbsten.katachi.docs.GenerateDocumentation
 *
 * // ./gradlew katachiDocs --arg mode=check
 * GenerateDocumentation.Args(mode = DocumentationMode.Check)
 * ```
 */
@ExperimentalKatachiApi
@Serializable
public enum class DocumentationMode {
    /**
     * Make the output directory hold exactly the pages this definition produces.
     *
     * With [GenerateDocumentation.Args.only], the pages it leaves out stay as they are.
     */
    @SerialName("write")
    Write,

    /**
     * Change nothing, and fail when the output directory is not already what a write would
     * leave behind.
     */
    @SerialName("check")
    Check,
}
