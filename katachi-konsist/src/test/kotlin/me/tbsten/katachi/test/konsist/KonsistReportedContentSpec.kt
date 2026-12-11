@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UnsatisfiedFileConstraint

/** What a Konsist violation reports: the path, the declaration and the line. */
class KonsistReportedContentSpec : FreeSpec({
    "報告される内容" - {
        "declaration と line が埋まる" {
            val violations = konsistRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                classes().must { false }
            }

            val rejected = violations.filterIsInstance<UnsatisfiedFileConstraint>().single()
            rejected.path shouldBe "src/PublicThing.kt"
            rejected.declaration shouldBe "PublicThing"
            rejected.line shouldBe 3
            rejected.constraintName shouldBe "規約"
            rejected.role.qualifiedName shouldBe "domain.UseCase"
        }

        "declarations().must { } が書けて、落ちた宣言が報告される" {
            // The reason `must` is bounded at `KoBaseProvider` rather than `KoPathProvider`:
            // `declarations()` comes back as `List<KoBaseDeclaration>`, whose only supertype is
            // `KoBaseProvider`. With the tighter bound the most natural Konsist query of all
            // would not compile, and the only thing left to write would be `assertTrue`.
            val violations = konsistRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                declarations().must { false }
            }

            val rejected = violations.filterIsInstance<UnsatisfiedFileConstraint>()
            rejected.map { it.path }.distinct() shouldContainExactly listOf("src/PublicThing.kt")
            // A file declaration carries a name and a path but no location at all, so it is
            // reported with `line = null` rather than being dropped or throwing. Konsist names
            // a file without its extension, which is why the first and third entries read the
            // same apart from the line.
            rejected.map { "${it.declaration}:${it.line}" } shouldContainExactly listOf(
                "PublicThing:null",
                "com.example:1",
                "PublicThing:3",
                "PublicThing.run:4",
            )
        }
    }
})
