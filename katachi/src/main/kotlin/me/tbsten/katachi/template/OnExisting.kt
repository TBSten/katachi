package me.tbsten.katachi.template

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.tbsten.katachi.ExperimentalKatachiApi

/**
 * What [GenerateCodeFromTemplate] does when a file it would write is already there.
 *
 * **Every choice applies to the whole set, never to one file**, so a run never leaves a set
 * partly regenerated.
 *
 * ## Example 1: pick the answer
 * ```kt
 * GenerateCodeFromTemplate.Args(template = listOf("UseCase"), onExisting = OnExisting.Overwrite)
 * ```
 *
 * ```sh
 * ./gradlew :architecture-test:katachiTemplate --arg template=UseCase --arg onExisting=overwrite
 * ```
 *
 * @see GenerateCodeFromTemplate
 */
@ExperimentalKatachiApi
@Serializable
public enum class OnExisting {
    /** Write nothing and fail. The default: there is no undo below a generator. */
    @SerialName("fail")
    Fail,

    /** Write nothing and succeed, which makes re-running a template harmless. */
    @SerialName("skip")
    Skip,

    /** Replace what is there. */
    @SerialName("overwrite")
    Overwrite,
}
