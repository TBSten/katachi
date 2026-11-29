@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.github.baole.konture.Konture
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.konture.KatachiKontureRuleRefusedException

/** Continues [KontureFailureSpec]. */
class KontureFailurePart2Spec : FreeSpec({
    "should() の無い規則" - {
        "reason=Failed になり、KatachiKontureRuleRefusedException が suite の名前を持つ" {
            val violations = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                files { that() nameEndsWith ".kt" }
            }

            val unchecked = violations.filterIsInstance<UncheckedFileConstraint>().single()
            unchecked.reason shouldBe UncheckedFileConstraintReason.Failed
            val cause = unchecked.cause.shouldBeInstanceOf<KatachiKontureRuleRefusedException>()
            cause.suite shouldBe "files"
            cause.role shouldBe "domain.UseCase"
            cause.constraintName shouldBe "規約"
            cause.message.orEmpty() shouldContain "Konture refused the files rule"
            cause.message.orEmpty() shouldContain "should()"
            cause.cause.shouldBeInstanceOf<AssertionError>()
        }

        "should() の無い規則が 2 つ目でも、1 つ目の違反は捨てて制約ごと落とす" {
            // A half-answered constraint would read as "these are all the violations", which it
            // is not. Refusing the whole constraint is what keeps the report honest.
            val violations = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                classes { should().beInternal() }
                classes { }
            }

            violations.filterIsInstance<UnsatisfiedFileConstraint>().size shouldBe 0
            violations.filterIsInstance<UncheckedFileConstraint>().single()
                .cause.shouldBeInstanceOf<KatachiKontureRuleRefusedException>().suite shouldBe "classes"
        }
    }
})
