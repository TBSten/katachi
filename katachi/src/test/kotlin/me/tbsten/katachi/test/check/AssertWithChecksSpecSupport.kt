package me.tbsten.katachi.test.check

import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.ViolationDetail
import me.tbsten.katachi.check.ViolationKind
import me.tbsten.katachi.check.assertNoErrors
import me.tbsten.katachi.check.internal.report
import me.tbsten.katachi.dsl.FileSelection
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.dsl.files.ProjectRoot
import me.tbsten.katachi.processor.ArchitectureProcessNoArgContext
import me.tbsten.katachi.processor.ArchitectureProcessorNoArg

/**
 * A violation the way a check outside katachi declares one: the public interface, plus
 * [Violation.details] for the values its block states.
 */
internal class TodoViolation(override val path: String) : Violation {
    override val kind: ViolationKind get() = ViolationKind.FileConstraint
    override val severity: Severity get() = Severity.Error
    override val label: String get() = "TodoRule"
    override val details: List<ViolationDetail>
        get() = listOf(ViolationDetail("Rule", "TODO"), ViolationDetail("Line", "12"))
}

/** A check outside katachi: it reads the context and answers with violations of its own. */
internal class TodoCheck(private vararg val paths: String = arrayOf("app/src/Foo.kt")) :
    ArchitectureProcessorNoArg<List<Violation>> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<List<Violation>> =
        runCatching { paths.map<String, Violation> { TodoViolation(it) }.assertNoErrors() }
}

/** A check that finds nothing, for proving the layout check runs without being asked for. */
internal class SilentCheck : ArchitectureProcessorNoArg<List<Violation>> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<List<Violation>> =
        runCatching { emptyList<Violation>().assertNoErrors() }
}

/** A check that is broken rather than failing: it throws instead of answering. */
internal class ThrowingCheck(private val failure: () -> Throwable) :
    ArchitectureProcessorNoArg<List<Violation>> {
    override fun process(context: ArchitectureProcessNoArgContext): Result<List<Violation>> =
        throw failure()
}

/**
 * A [FileSelection] whose walk sees no file at all.
 *
 * It is what lets a spec exercise the overloads that reach the **real** file system without
 * the repository's own contents deciding the answer: the project root is still found the real
 * way, and the layout check then has nothing to report, so whatever turns up in the report
 * came from a check that was passed in.
 */
internal object SelectsNothing : FileSelection {
    override fun fileSystemFor(
        delegate: KatachiFileSystem,
        projectRoot: ProjectRoot,
    ): KatachiFileSystem = object : KatachiFileSystem by delegate {
        override fun list(directory: FsPath): List<FsPath> = emptyList()
    }
}
