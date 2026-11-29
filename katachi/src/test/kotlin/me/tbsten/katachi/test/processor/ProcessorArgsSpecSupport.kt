package me.tbsten.katachi.test.processor

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.processor.ArchitectureDeclarationContext
import me.tbsten.katachi.processor.ArchitectureProcessContext
import me.tbsten.katachi.processor.ArchitectureProcessNoArgContext
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.processor.ArchitectureProcessorNoArg
import me.tbsten.katachi.processor.internal.FakeArchitectureProcessContext
import me.tbsten.katachi.processor.internal.checkNoUnknownArgs
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/** Runs `checkNoUnknownArgs` against a context that refuses to be read. */
internal fun check(
    selected: List<Pair<String, ArchitectureProcessor<*, *>>>,
    values: Map<String, String>,
    architecture: Architecture = architecture { },
) = checkNoUnknownArgs(
    selected = selected,
    // ForbiddenFileSystem: the check runs before any processor does, so answering "is this key a
    // typo" may not walk the project. A context that throws on every read is what holds that.
    context = FakeArchitectureProcessContext(
        architecture = architecture,
        args = Unit,
        fileSystem = ForbiddenFileSystem,
        rawArgs = values,
    ),
    values = values,
)

@Serializable
internal enum class Kind { A, B }

@Serializable
internal data class BasicArgs(
    val name: String,
    val count: Int = 1,
    val dryRun: Boolean = false,
    val kind: Kind = Kind.A,
)

@Serializable
internal data class StringArgs(val value: String)

@Serializable
internal data class ListArgs(val tags: List<String> = emptyList())

@Serializable
internal data class SetArgs(val tags: Set<String> = emptySet())

@Serializable
internal data class IntListArgs(val values: List<Int> = emptyList())

@Serializable
internal data class RequiredArgs(val roleName: String)

@Serializable
internal data class IntArgs(val count: Int)

@Serializable
internal data class MapArgs(val labels: Map<String, String> = emptyMap())

@Serializable
internal data class Inner(val value: String = "")

@Serializable
internal data class NestedArgs(val name: String, val inner: Inner = Inner())

@Serializable
internal data class RoleNameArgs(val roleName: String)

internal object NoArgProcessor : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> = runCatching { }
}

internal object RoleNameProcessor : ArchitectureProcessor<RoleNameArgs, Unit> {
    override val argsSerializer: KSerializer<RoleNameArgs> = RoleNameArgs.serializer()

    override fun process(context: ArchitectureProcessContext<RoleNameArgs>): Result<Unit> = runCatching { }
}

/** Answers with one name that no `Args` field declares, the way a template answers with a role's. */
internal object UndeclaredNameProcessor : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> = runCatching { }

    override fun undeclaredArgNames(context: ArchitectureDeclarationContext): Set<String> =
        setOf("greeting")
}

/** Breaks the contract that `undeclaredArgNames` never throws, so the run can be seen surviving it. */
internal object ThrowingUndeclaredNameProcessor : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> = runCatching { }

    override fun undeclaredArgNames(context: ArchitectureDeclarationContext): Set<String> =
        throw IllegalStateException("undeclaredArgNames should not be trusted to behave")
}

/**
 * The example in [ArchitectureProcessor.undeclaredArgNames]'s KDoc, compiled.
 *
 * Kept here rather than only in the KDoc because that example used to return role *names* as the
 * accepted argument names, which compiles and is wrong: it would accept `--arg UseCase=...` and
 * go on calling every real key a typo. An example nobody runs drifts from the thing it explains.
 */
internal object AnnotateRoles : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> = runCatching {
        for ((role, note) in context.rawArgs) context.log("$role: $note")
    }

    override fun undeclaredArgNames(context: ArchitectureDeclarationContext): Set<String> =
        context.roles.map { it.qualifiedName }.toSet()
}
