package me.tbsten.katachi.kotlin.engine.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException
import me.tbsten.katachi.KatachiInternalException

/**
 * The classpath given for the Kotlin engine holds no engine this JVM can create.
 *
 * It is the build that names that classpath, so the build is what to fix: the jars of
 * `katachi-kotlin-engine` and everything it depends on at run time have to be on it, and
 * `katachi-kotlin` itself must not be.
 *
 * ## Example 1: a classpath that names the wrong jars
 * ```kt
 * val failure = shouldThrow<KatachiKotlinEngineUnloadableException> {
 *     KotlinEngineLoader.load(listOf("/tmp/empty.jar"))
 * }
 * failure.classpath shouldBe listOf("/tmp/empty.jar")
 * ```
 *
 * @property classpath the entries the engine was looked for in.
 */
@InternalKatachiApi
public class KatachiKotlinEngineUnloadableException internal constructor(
    /** The entries the engine was looked for in. */
    public val classpath: List<String>,
    cause: Throwable?,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            "The Kotlin engine could not be created from the ${classpath.size} " +
                "${if (classpath.size == 1) "entry" else "entries"} of the system property " +
                "\"${KotlinEngineLoader.CLASSPATH_PROPERTY}\".",
        )
        appendLine(
            if (cause == null) {
                "The class ${KotlinEngineLoader.ENGINE_CLASS} found there is not the engine this katachi-kotlin talks to, " +
                    "which happens when katachi-kotlin itself is among those entries."
            } else {
                "The class ${KotlinEngineLoader.ENGINE_CLASS} could not be loaded from them: " +
                    "${cause::class.simpleName}: ${cause.message}."
            },
        )
        append(
            "Set the property to the run time classpath of katachi-kotlin-engine of the same version as katachi-kotlin, " +
                "resolved in a configuration of its own.",
        )
    },
    cause = cause,
)

/**
 * The Kotlin engine threw while it was reading or resolving.
 *
 * **This is a bug in katachi-kotlin, not in your definition.** Nothing you write causes it;
 * please report it at https://github.com/TBSten/katachi/issues with the cause it carries.
 *
 * ## Example 1: recognise it as a katachi bug rather than a failed rule
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert(FileConstraintCheck())
 * }
 * val cause = failure.violations.filterIsInstance<UncheckedFileConstraint>()
 *     .single().cause.shouldBeInstanceOf<KatachiKotlinEngineFailureException>()
 * cause.operation shouldBe "resolving the names of /repo/app/Main.kt"
 * ```
 *
 * @property operation what the engine was asked to do, as it reads after "while".
 */
@InternalKatachiApi
public class KatachiKotlinEngineFailureException internal constructor(
    /** What the engine was asked to do, as it reads after "while". */
    public val operation: String,
    cause: Throwable,
) : KatachiInternalException(
    message = """
        The Kotlin engine failed while $operation: ${cause::class.simpleName}: ${cause.message}.
        The engine reads Kotlin through the Kotlin Analysis API, and an exception out of it is one katachi-kotlin did not expect.
        This is a bug in katachi-kotlin. Please report it at https://github.com/TBSten/katachi/issues.
    """.trimIndent(),
    cause = cause,
)
