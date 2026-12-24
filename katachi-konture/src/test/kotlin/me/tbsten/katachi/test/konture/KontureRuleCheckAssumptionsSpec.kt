@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package me.tbsten.katachi.test.konture

import io.github.baole.konture.ClassesRuleBuilder
import io.github.baole.konture.FilesRuleBuilder
import io.github.baole.konture.FunctionsRuleBuilder
import io.github.baole.konture.Konture
import io.github.baole.konture.PropertiesRuleBuilder
import io.github.baole.konture.core.KontureLogger
import io.github.baole.konture.core.LogLevel
import io.github.baole.konture.core.model.Severity
import io.github.baole.konture.core.model.ViolationReport
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotStartWith
import java.util.concurrent.atomic.AtomicReference
import me.tbsten.katachi.konture.KontureConstraintScope
import me.tbsten.katachi.konture.internal.audited
import me.tbsten.katachi.konture.konture
import me.tbsten.katachi.test.fixture.fixtureProject

/** Continues [KontureAssumptionsSpec]: how `*RuleBuilder.check()` runs — on the calling thread, with thread-local settings, throwing its own `AssertionError`s, and with the vocabulary the KDoc shows. */
class KontureRuleCheckAssumptionsSpec : FreeSpec({
    "(10) KontureLogger.logger と Konture.failOnSeverity は ThreadLocal で、別スレッドに漏れない" {
        val mine: (LogLevel, String, Throwable?) -> Unit = { _, _, _ -> }
        val seenLogger = AtomicReference<((LogLevel, String, Throwable?) -> Unit)?>(null)
        val seenSeverity = AtomicReference<Severity?>(Severity.WARNING)

        val setter = Thread {
            KontureLogger.logger = mine
            Konture.failOnSeverity = null
            val observer = Thread {
                seenLogger.set(KontureLogger.logger)
                seenSeverity.set(Konture.failOnSeverity)
            }
            observer.start()
            observer.join()
        }
        setter.start()
        setter.join()

        seenLogger.get() shouldNotBe mine
        seenSeverity.get() shouldBe Severity.ERROR
        // And this thread's own logger is still Konture's default, not `mine`.
        KontureLogger.logger shouldNotBe mine
    }

    "(14) KDoc に書いた語彙がそのままコンパイルできる" {
        // Nothing runs these. That they compile is the assertion: a renamed or deprecated
        // Konture spelling in a documented example would be an unresolved reference, or under
        // `-Werror` a deprecation, rather than a wrong answer.
        val fromScopeKDoc: KontureConstraintScope.() -> Unit = {
            classes { should() notDependOnPackages "androidx.compose.." }
            files { should() nameEndsWith "UseCase.kt" }
            classes { that() nameEndsWith "UseCase"; should().bePublic() }
            functions { that() haveName "invoke"; should().bePublic() }
            properties { should().beVal() }
            classes { should().beInternal() }
        }
        val fromKontureKDoc: KontureConstraintScope.() -> Unit = {
            classes { should() notDependOnPackages "com.google.devtools.ksp.." }
        }

        listOf(fromScopeKDoc, fromKontureKDoc).size shouldBe 2
    }

    "(15) *RuleBuilder.check() は呼び出したスレッドで完結し、Konture.parallel を読まない" {
        // `audited { }` switches thread local state; that only works if the predicates run on the
        // thread that called `check()`. Konture reads `parallel` in `KontureContext.verifyAll` alone.
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            val graph = graphOf(root, "src/PublicThing.kt")
            val seen = mutableSetOf<Thread>()
            val parallelBefore = Konture.parallel
            Konture.parallel = true
            try {
                audit {
                    ClassesRuleBuilder(graph).apply {
                        allowEmpty()
                        should() satisfy { seen += Thread.currentThread(); true }
                    }.check(graph)
                }
            } finally {
                Konture.parallel = parallelBefore
            }
            seen shouldBe setOf(Thread.currentThread())
        }
    }

    "(19) should() 無しの AssertionError は *RuleBuilder.check が投げ、satisfy { } の中の AssertionError はそうでない" {
        // What `KontureFileConstraint` reads off the first stack frame to tell a refused rule from
        // a predicate that asserted.
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            val graph = graphOf(root, "src/PublicThing.kt")

            val refused = audit {
                shouldThrow<AssertionError> { ClassesRuleBuilder(graph).apply { allowEmpty() }.check(graph) }
            }
            refused.stackTrace.first().className shouldBe "io.github.baole.konture.ClassesRuleBuilder"
            refused.stackTrace.first().methodName shouldBe "check"

            val fromPredicate = audit {
                shouldThrow<AssertionError> {
                    ClassesRuleBuilder(graph).apply {
                        allowEmpty()
                        should() satisfy { throw AssertionError("mine") }
                    }.check(graph)
                }
            }
            fromPredicate.stackTrace.first().className shouldNotStartWith "io.github.baole.konture."
        }
    }

    "(22) 4 つの *RuleBuilder.check は空の選択でも自分で AssertionError を投げ、allowEmpty() を足して聞き直すと should() があれば空の report、無ければまた投げる" {
        // What `KontureFileConstraint` relies on to tell an empty selection from a rule with no
        // `should()` without reading Konture's message, which is translated by the default locale.
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            val graph = graphOf(root, "src/PublicThing.kt")
            val emptyRules: List<Pair<String, (Boolean, Boolean) -> ViolationReport>> = listOf(
                "io.github.baole.konture.FilesRuleBuilder" to { allow, withShould ->
                    FilesRuleBuilder(graph).apply {
                        if (allow) allowEmpty()
                        that().inPackage("com.nowhere..")
                        if (withShould) should() nameEndsWith ".kt"
                    }.check(graph)
                },
                "io.github.baole.konture.ClassesRuleBuilder" to { allow, withShould ->
                    ClassesRuleBuilder(graph).apply {
                        if (allow) allowEmpty()
                        that().inPackage("com.nowhere..")
                        if (withShould) should().bePublic()
                    }.check(graph)
                },
                "io.github.baole.konture.FunctionsRuleBuilder" to { allow, withShould ->
                    FunctionsRuleBuilder(graph).apply {
                        if (allow) allowEmpty()
                        that().haveName("nothing")
                        if (withShould) should().bePublic()
                    }.check(graph)
                },
                "io.github.baole.konture.PropertiesRuleBuilder" to { allow, withShould ->
                    PropertiesRuleBuilder(graph).apply {
                        if (allow) allowEmpty()
                        that().haveName("nothing")
                        if (withShould) should().beVal()
                    }.check(graph)
                },
            )
            for ((builder, rule) in emptyRules) {
                withClue(builder) {
                    val empty = audit { shouldThrow<AssertionError> { rule(false, true) } }
                    empty.stackTrace.first().className shouldBe builder
                    empty.stackTrace.first().methodName shouldBe "check"
                    // The empty selection is asserted before the missing `should()`.
                    audit { shouldThrow<AssertionError> { rule(false, false) } }.message shouldBe empty.message
                    audit { rule(true, true) }.violations.shouldBeEmpty()
                    val noShould = audit { shouldThrow<AssertionError> { rule(true, false) } }
                    noShould.message shouldNotBe empty.message
                    noShould.stackTrace.first().className shouldBe builder
                }
            }
        }
    }
})
