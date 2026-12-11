package me.tbsten.katachi.test.processor

import io.kotest.matchers.shouldBe
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.ViolationKind
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.processor.ArchitectureDeclarationContext
import me.tbsten.katachi.processor.ArchitectureProcessContext
import me.tbsten.katachi.processor.ArchitectureProcessNoArgContext
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.processor.ArchitectureProcessorNoArg

// The processors and the fake file system that ProcessorRunSpec, ProcessorRunOutputSpec, ProcessorRunArgsSpec and ProcessorRunFailureSpec run.

internal object UndeclaredNamesBoomProcessor : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> = runCatching { }

    override fun undeclaredArgNames(context: ArchitectureDeclarationContext): Set<String> =
        throw IllegalStateException("undeclared names boom")
}

internal fun ArchitectureProcessor<*, *>.shouldBeInstanceOfNoArgClassProcessor() {
    this shouldBe NoArgClassProcessor()
}

/** A minimal fake tree that has whatever `findProjectRoot` needs and nothing else. */
internal fun fakeFileSystemFor(): KatachiFileSystem =
    object : KatachiFileSystem {
        override val workingDirectory: FsPath = FsPath.of("/repo")
        override fun exists(path: FsPath): Boolean =
            path == workingDirectory || path == workingDirectory / "gradlew"
        override fun isDirectory(path: FsPath): Boolean = path == workingDirectory
        override fun list(directory: FsPath): List<FsPath> = emptyList()
    }

/** Counts calls to [list], the way `ArchitectureProcessContextSpec` proves a walk is shared. */
internal class RunCountingFileSystem(private val delegate: KatachiFileSystem) : KatachiFileSystem {
    var listCalls: Int = 0
        private set

    override val workingDirectory: FsPath get() = delegate.workingDirectory

    override fun exists(path: FsPath): Boolean = delegate.exists(path)

    override fun isDirectory(path: FsPath): Boolean = delegate.isDirectory(path)

    override fun list(directory: FsPath): List<FsPath> {
        listCalls++
        return delegate.list(directory)
    }
}

internal object ObjectProcessor : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> = runCatching { }
}

internal class NoArgClassProcessor : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> = runCatching { }

    override fun equals(other: Any?): Boolean = other is NoArgClassProcessor
    override fun hashCode(): Int = NoArgClassProcessor::class.hashCode()
}

internal class RequiresArgumentProcessor(@Suppress("UNUSED_PARAMETER") prefix: String) :
    ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> = runCatching { }
}

/** Did its job, and the answer is that the run does not pass. */
internal object AnswersNoProcessor : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> =
        runCatching {
            throw IllegalStateException("2 roles are still named Todo.\nRename them before the release.")
        }
}

internal object NamesProcessor : ArchitectureProcessorNoArg<List<String>> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<List<String>> =
        runCatching { listOf("first", "second") }
}

/** Answers one warning, so the run succeeds and prints it under `[OK]`. */
internal object FoundProcessor : ArchitectureProcessorNoArg<List<Violation>> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<List<Violation>> =
        runCatching { listOf(FoundViolation) }
}

internal object FoundViolation : Violation {
    override val path: String = "app/src/Foo.kt"
    override val kind: ViolationKind = ViolationKind.FileConstraint
    override val severity: Severity = Severity.Warning
    override val label: String = "FoundIt"
}

internal class NotAProcessor

internal object RunLoggingProcessor : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> = runCatching {
        context.log("hello")
    }
}

internal object BoomProcessor : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> {
        throw IllegalStateException("boom message")
    }
}

internal object ValueProcessor : ArchitectureProcessorNoArg<Int> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Int> =
        runCatching { 42 }
}

@Serializable
internal data class RunRoleNameArgs(val roleName: String = "")

internal object RunRoleNameProcessor : ArchitectureProcessor<RunRoleNameArgs, Unit> {
    override val argsSerializer: KSerializer<RunRoleNameArgs> = RunRoleNameArgs.serializer()

    override fun process(context: ArchitectureProcessContext<RunRoleNameArgs>): Result<Unit> = runCatching { }
}

internal object RanFlag {
    var ran: Boolean = false
}

internal object RecordsRunProcessor : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> = runCatching {
        RanFlag.ran = true
    }
}

internal object FilesReadingProcessorA : ArchitectureProcessorNoArg<List<String>> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<List<String>> =
        runCatching { context.roles.flatMap { context.filesOf(it) } }
}

internal object FilesReadingProcessorB : ArchitectureProcessorNoArg<List<String>> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<List<String>> =
        runCatching { context.roles.flatMap { context.filesOf(it) } }
}


/** A processor whose vocabulary is not in its `Args`, the way a template's parameters are not. */
internal object UndeclaredNameRunProcessor : ArchitectureProcessorNoArg<Unit> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<Unit> = runCatching { }

    override fun undeclaredArgNames(context: ArchitectureDeclarationContext): Set<String> =
        setOf("greeting")
}

internal data class Seen(val roleName: String, val rawArgs: Map<String, String>)

internal object RecordingProcessorA : ArchitectureProcessor<RunRoleNameArgs, Unit> {
    var seen: Seen? = null
    override val argsSerializer: KSerializer<RunRoleNameArgs> = RunRoleNameArgs.serializer()

    override fun process(context: ArchitectureProcessContext<RunRoleNameArgs>): Result<Unit> = runCatching {
        seen = Seen(context.args.roleName, context.rawArgs)
    }
}

internal object RecordingProcessorB : ArchitectureProcessor<RunRoleNameArgs, Unit> {
    var seen: Seen? = null
    override val argsSerializer: KSerializer<RunRoleNameArgs> = RunRoleNameArgs.serializer()

    override fun process(context: ArchitectureProcessContext<RunRoleNameArgs>): Result<Unit> = runCatching {
        seen = Seen(context.args.roleName, context.rawArgs)
    }
}
