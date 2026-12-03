package me.tbsten.katachi.dsl

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.KatachiDeclarationException

/**
 * `enumParameter(entries)` was given an enum with no entries.
 *
 * No `--arg` value could ever be read as such an enum, so every run of the template would fail.
 * It is refused where it is declared, like a bad `file()` name.
 *
 * ## Example 1: declare an enum parameter over an enum that has entries
 * ```kt
 * enum class Visibility { Public, Internal } // an enum with no entries here is what is refused
 *
 * val arch = architecture {
 *     "domain".group {
 *         "UseCase".role {
 *             layout {
 *                 "useCase" / "GetUserUseCase.kt".file()
 *                     .template {
 *                         val visibility by enumParameter(Visibility.entries)
 *                         "${visibility.name.lowercase()} class GetUserUseCase"
 *                     }
 *             }
 *         }
 *     }
 * }
 * arch.allRoles.single().name shouldBe "UseCase"
 * ```
 *
 * @see TemplateScope.enumParameter
 */
@ExperimentalKatachiApi
public class KatachiEmptyEnumTemplateParameterException internal constructor(
    /** The role whose template declared it. */
    public val role: String,
    /** Where `enumParameter()` was called. */
    public val declaredAt: DeclarationSite,
) : KatachiDeclarationException(
    message = buildString {
        appendLine(
            """enumParameter() of role "$role" declared at $declaredAt was given an enum with """ +
                "no entries.",
        )
        appendLine(
            "No --arg value could ever be read as it, so every run of this template would fail.",
        )
        append("Give the enum at least one entry, or declare the parameter with stringParameter().")
    },
)
