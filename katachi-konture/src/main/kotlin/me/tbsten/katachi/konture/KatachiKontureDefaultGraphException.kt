package me.tbsten.katachi.konture

import me.tbsten.katachi.KatachiDeclarationException

/**
 * A `konture { }` block reached for Konture's default project graph.
 *
 * katachi builds a graph from the covered files alone and never produces the `layout_v2.json`
 * Konture's Gradle plugin writes, so anything that reads `Konture.projectGraph` — `Konture.files()`,
 * `Konture.scope`, `architecture { }` — finds no graph and throws. [KontureDefaultGraphShadows]
 * makes the common spellings compile errors; this is what the rest of them, and a suppressed
 * shadow, turn into. Only a failure that actually went through `Konture.projectGraph` is
 * classified so: a `require` or `check` of the reader's own, or Konture refusing an argument,
 * keeps its own exception.
 *
 * ## Example 1: catch a block that used Konture's own entry point
 * ```kt
 * val failure = shouldThrow<KatachiArchitectureAssertionError> {
 *     projectArchitecture.assert(FileConstraintCheck())
 * }
 * val cause = failure.violations.filterIsInstance<UncheckedFileConstraint>()
 *     .single().cause.shouldBeInstanceOf<KatachiKontureDefaultGraphException>()
 * cause.spelling
 * ```
 *
 * @property spelling the entry point that was written, or the exception type Konture threw.
 */
public class KatachiKontureDefaultGraphException internal constructor(
    /**
     * The entry point that was written, or the exception type Konture threw when the call is not
     * one katachi shadows.
     */
    public val spelling: String,
    cause: Throwable?,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            "A konture { } block reached Konture's default project graph through $spelling" +
                (cause?.let { ": ${it.firstLine()}" } ?: "."),
        )
        appendLine(
            "katachi does not write layout_v2.json and builds its graph from the covered files " +
                "alone, so Konture's default graph does not exist here and would not know " +
                "which files the constraint covers.",
        )
        append(
            "Inside konture { } write files { }, classes { }, functions { } or properties { }; " +
                "module rules need Konture's own Gradle plugin in a test module of their own.",
        )
    },
    cause = cause,
)

private fun Throwable.firstLine(): String = toString().lineSequence().first()
