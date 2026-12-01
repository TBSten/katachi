package me.tbsten.katachi.processor.internal

import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.processor.KatachiProcessorNotInstantiableException
import me.tbsten.katachi.processor.KatachiProcessorTypeException

internal data class ProcessorRunSummary(
    val succeeded: Int,
    val failed: Int,
    val failures: List<ProcessorFailure> = emptyList(),
)

internal class ProcessorFailure(val key: String, val cause: Throwable) {
    override fun toString(): String = "ProcessorFailure($key, $cause)"
}

// INSTANCE and the constructor are made accessible: a generated caller outside the class's module cannot reach
// non-public declarations.
internal fun instantiateProcessor(type: Class<*>): ArchitectureProcessor<*, *> {
    val instance = runCatching {
        type.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
    }.recoverCatching {
        type.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
    }.getOrElse { cause -> throw KatachiProcessorNotInstantiableException(type, cause) }

    return instance as? ArchitectureProcessor<*, *> ?: throw KatachiProcessorTypeException(type)
}
