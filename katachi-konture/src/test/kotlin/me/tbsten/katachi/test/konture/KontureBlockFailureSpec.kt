@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.github.baole.konture.Konture
import io.github.baole.konture.scope
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.konture.KatachiKontureDefaultGraphException
import me.tbsten.katachi.konture.KatachiKontureDirectAssertionException
import me.tbsten.katachi.konture.konture

/** What leaves the block itself: an `AssertionError` (6), the unshadowed default graph (7), and the exceptions katachi must not catch, as [KontureFailureSpec] numbers them. */
class KontureBlockFailureSpec : FreeSpec({
    "ブロックの中から AssertionError が出る" - {
        "手で呼んだ check() は KatachiKontureDirectAssertionException になる" {
            // Under audit a hand-written `check()` on a complete rule returns a report that is
            // dropped; on an incomplete one Konture still asserts, and that assertion is the
            // reader's own doing rather than a rule's answer.
            val violations = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                classes { check() }
            }

            val cause = violations.filterIsInstance<UncheckedFileConstraint>().single()
                .cause.shouldBeInstanceOf<KatachiKontureDirectAssertionException>()
            cause.spelling shouldBe "AssertionError"
            cause.suite shouldBe null
            cause.message.orEmpty() shouldContain "A konture { } block called Konture's own AssertionError"
            cause.message.orEmpty() shouldContain "with that() ... should() instead"
        }

        "規則の述語が投げた AssertionError は should() 無しと区別され、suite の名前を持つ" {
            // Konture runs `satisfy { }` on each declaration with nothing catching what it throws,
            // so a predicate that asserts comes out of `check()` as an AssertionError too. It must
            // not be reported as "end the rule with should()": the rule has one.
            val violations = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                classes { should() satisfy { throw AssertionError("asserted in a predicate") } }
            }

            val unchecked = violations.filterIsInstance<UncheckedFileConstraint>().single()
            unchecked.reason shouldBe UncheckedFileConstraintReason.Failed
            val cause = unchecked.cause.shouldBeInstanceOf<KatachiKontureDirectAssertionException>()
            cause.suite shouldBe "classes"
            cause.spelling shouldBe "AssertionError"
            cause.message.orEmpty() shouldContain
                "came out of the classes rule of a konture { } block while Konture was evaluating it: " +
                "java.lang.AssertionError: asserted in a predicate"
            cause.message.orEmpty() shouldContain "Return a Boolean from the predicate"
            cause.message.orEmpty().contains("should()") shouldBe false
        }
    }

    "shadow されていない綴りで既定の graph に触る" - {
        "Konture.scope は KatachiKontureDefaultGraphException になり、layout_v2.json の話が cause に残る" {
            val violations = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                Konture.scope
            }

            val cause = violations.filterIsInstance<UncheckedFileConstraint>().single()
                .cause.shouldBeInstanceOf<KatachiKontureDefaultGraphException>()
            cause.spelling shouldBe "IllegalArgumentException"
            cause.message.orEmpty() shouldContain "reached Konture's default project graph through IllegalArgumentException"
            cause.message.orEmpty() shouldContain "layout_v2.json"
            cause.message.orEmpty() shouldContain "module rules need Konture's own Gradle plugin"
        }

        "利用者自身の require / error は既定の graph の話にされず、そのまま cause になる" {
            // The same two exception types, thrown by the reader rather than by Konture reaching
            // for its default graph. Dressing them up as KatachiKontureDefaultGraphException would
            // tell the reader about layout_v2.json for a message of their own.
            val fromRequire = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                classes { require(false) { "mine" } }
            }.filterIsInstance<UncheckedFileConstraint>().single().cause.shouldBeInstanceOf<Throwable>()
            fromRequire::class shouldBe IllegalArgumentException::class
            fromRequire.message shouldBe "mine"

            val fromError = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                error("also mine")
            }.filterIsInstance<UncheckedFileConstraint>().single().cause.shouldBeInstanceOf<Throwable>()
            fromError::class shouldBe IllegalStateException::class
            fromError.message shouldBe "also mine"
        }
    }

    "握ってはいけない例外は規則の述語の中からも素通りする" {
        val fatals = listOf<() -> Throwable>(
            { StackOverflowError() },
            { InterruptedException("stop") },
            { NoClassDefFoundError("SomeClass") },
        )

        for (fatal in fatals) {
            val thrown = shouldThrow<Throwable> {
                kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                    classes { should() satisfy { throw fatal() } }
                }
            }
            thrown::class shouldBe fatal()::class
        }
    }
})
