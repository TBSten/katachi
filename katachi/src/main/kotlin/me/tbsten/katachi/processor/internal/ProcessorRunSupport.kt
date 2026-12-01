package me.tbsten.katachi.processor.internal

import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.processor.ArchitectureProcessContext
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.processor.decodeFromStringMap

internal class HeldBack(val violations: List<Violation>, val trailer: List<String>)

// Passing the star-projected processor to erase captures both type parameters, so no cast is needed.
internal class ErasedProcessor<Args, R>(
    private val processor: ArchitectureProcessor<Args, R>,
) {
    fun run(
        base: ArchitectureProcessContext<*>,
        rawArgs: Map<String, String>,
        onLog: (String) -> Unit,
    ): Result<R> {
        val decodedArgs = decodeFromStringMap(processor.argsSerializer, rawArgs)
        return processor.process(base.withArgs(decodedArgs, onLog))
    }
}

internal fun <Args, R> erase(
    processor: ArchitectureProcessor<Args, R>,
): ErasedProcessor<Args, R> = ErasedProcessor(processor)
