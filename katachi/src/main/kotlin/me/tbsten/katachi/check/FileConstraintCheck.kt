package me.tbsten.katachi.check

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.check.internal.assertNoErrors
import me.tbsten.katachi.check.internal.violationsOf
import me.tbsten.katachi.dsl.FileConstraintSubject
import me.tbsten.katachi.dsl.internal.DeclaredFileConstraint
import me.tbsten.katachi.dsl.internal.captureDeclarationSite
import me.tbsten.katachi.internal.runProcessorCatching
import me.tbsten.katachi.processor.ArchitectureProcessNoArgContext
import me.tbsten.katachi.processor.ArchitectureProcessorNoArg
import me.tbsten.katachi.processor.internal.ProjectWalk
import me.tbsten.katachi.processor.internal.projectWalk
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * The check that evaluates `fileConstraint { }` blocks — the `konsist { }` ones included.
 *
 * It is not run unless it is asked for. `assert()` checks the layout only;
 * `assert(FileConstraintCheck())` also runs the constraints. A constraint no check evaluated is
 * reported as [UncheckedFileConstraintReason.NotEvaluated] rather than passing quietly.
 *
 * Passing it twice changes nothing: no violation is counted twice. A constraint that could not
 * be evaluated is reported as an [UncheckedFileConstraint].
 *
 * Like [LayoutCheck], it is not registered with the Gradle plugin by default. The module still
 * needs `me.tbsten.katachi:katachi-konsist` on its test classpath for the `konsist { }` blocks
 * to be evaluated at all.
 *
 * ## Evaluating in parallel
 *
 * By default the constraints run one after another on the calling thread. With
 * `parallelism = n` up to `n` of them run at once, each on a thread of its own, and the answer
 * is still put together in declaration order, so the report reads exactly as it would have.
 * It is off by default because the blocks are the caller's code: a block that writes to state
 * it shares with another block is only safe while they take turns. [FileConstraintSubject.memo]
 * is safe either way. Registered by name from Gradle, the check always runs one at a time.
 *
 * ## Example 1: the one line a project adds to evaluate its constraints
 * ```kt
 * @OptIn(ExperimentalKatachiApi::class)
 * class ProjectArchitectureTest {
 *     @Test
 *     fun `the project matches its declaration`() = projectArchitecture.assert(FileConstraintCheck())
 * }
 * ```
 *
 * ## Example 2: read which files the constraints rejected
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert(FileConstraintCheck())
 * }
 * failure.violations.filterIsInstance<UnsatisfiedFileConstraint>().map { it.path }
 * ```
 *
 * ## Example 3: run it from the command line
 * ```kts
 * // architecture-test/build.gradle.kts
 * katachi {
 *     processors {
 *         register("fileConstraint", "me.tbsten.katachi.check.FileConstraintCheck")
 *     }
 * }
 * ```
 * ```sh
 * ./gradlew :architecture-test:katachiFileConstraint
 * ```
 *
 * ## Example 4: evaluate the constraints on several threads
 * ```kt
 * projectArchitecture.assert(
 *     FileConstraintCheck(parallelism = Runtime.getRuntime().availableProcessors()),
 * )
 * ```
 *
 * @property parallelism how many constraints may be evaluated at once; `1`, the default,
 *   evaluates them one at a time on the calling thread.
 * @throws KatachiInvalidFileConstraintParallelismException when
 *   [parallelism][FileConstraintCheck.parallelism] is less than 1.
 * @constructor Takes how many constraints may run at once, one unless given.
 */
@ExperimentalKatachiApi
public class FileConstraintCheck(
    public val parallelism: Int = 1,
) : ArchitectureProcessorNoArg<List<Violation>> {
    init {
        if (parallelism < 1) {
            throw KatachiInvalidFileConstraintParallelismException(parallelism, captureDeclarationSite())
        }
    }

    /** Evaluates every constraint of this run that nothing has evaluated yet. */
    override fun process(context: ArchitectureProcessNoArgContext): Result<List<Violation>> =
        runProcessorCatching {
            val walk = context.projectWalk
            // Handed the same constraint twice in one run — `assert(FileConstraintCheck(),
            // FileConstraintCheck())` — the second pass has nothing left to answer for.
            val pending = walk.declaredFileConstraints.filterNot { walk.hasEvaluated(it) }
            val violations = if (parallelism == 1 || pending.size < 2) {
                pending.flatMap { declared ->
                    walk.markEvaluated(declared)
                    violationsOf(walk, declared, walk.filesUnder(declared))
                }
            } else {
                evaluateInParallel(walk, pending, parallelism)
            }
            violations.assertNoErrors(walk.projectRoot)
        }

    /** `FileConstraintCheck`, with `(parallelism=<n>)` when it runs more than one at once. */
    override fun toString(): String =
        if (parallelism == 1) "FileConstraintCheck" else "FileConstraintCheck(parallelism=$parallelism)"
}

// Constraint bookkeeping stays on the calling thread, in sequential order: a constraint is marked evaluated when its answer is collected.
private fun evaluateInParallel(
    walk: ProjectWalk,
    pending: List<DeclaredFileConstraint>,
    parallelism: Int,
): List<Violation> {
    val files = pending.map { walk.filesUnder(it) }
    // A backend may load classes through the context class loader (Gradle's test workers set
    // one), and a pool thread would otherwise carry the system loader.
    val loader = Thread.currentThread().contextClassLoader
    val created = AtomicInteger()
    val pool = Executors.newFixedThreadPool(minOf(parallelism, pending.size)) { task ->
        Thread(task, "katachi-file-constraint-${created.incrementAndGet()}").apply {
            isDaemon = true
            contextClassLoader = loader
        }
    }
    try {
        val answers = pending.mapIndexed { index, declared ->
            pool.submit(Callable { violationsOf(walk, declared, files[index]) })
        }
        return pending.zip(answers).flatMap { (declared, answer) ->
            walk.markEvaluated(declared)
            // `violationsOf` already keeps whatever a constraint throws as its answer, so what
            // arrives here is what the one-at-a-time path would have thrown: rethrown as is.
            try {
                answer.get()
            } catch (wrapped: ExecutionException) {
                throw wrapped.cause ?: wrapped
            }
        }
    } finally {
        pool.shutdownNow()
    }
}
