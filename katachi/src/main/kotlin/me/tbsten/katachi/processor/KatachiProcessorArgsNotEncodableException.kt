package me.tbsten.katachi.processor

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException

/**
 * The arguments of processors combined with `+` were asked to be encoded, which katachi does not support.
 *
 * Read each processor's own `Args` value directly instead.
 *
 * ## Example 1: a combined serializer cannot write values back
 * ```kt
 * val combined = LayoutCheck() + FileConstraintCheck()
 * shouldThrow<KatachiProcessorArgsNotEncodableException> {
 *     Json.encodeToString(combined.argsSerializer, Unit to Unit)
 * }
 * ```
 *
 * @property serialName the combined serializer's serial name.
 * @see plus
 */
@ExperimentalKatachiApi
public class KatachiProcessorArgsNotEncodableException internal constructor(
    public val serialName: String,
) : KatachiDeclarationException(
    message = buildString {
        appendLine("Processor arguments of $serialName cannot be encoded.")
        appendLine(
            "katachi only reads processor arguments from --arg key=value; there is no format " +
                "to write them back out to.",
        )
        append("Read each processor's own Args value directly if you need it.")
    },
)
