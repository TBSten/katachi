@file:Suppress("DEPRECATION")
package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.KatachiInvalidTemplateSetException
import me.tbsten.katachi.dsl.KatachiInvalidTemplateSetException.Problem
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.TemplateSetMode
import me.tbsten.katachi.dsl.internal.replayTemplateSet

/** The messages of the template set exceptions. */
class TemplateSetExceptionMessageSpec : FreeSpec({
    "例外の文面" - {
        fun every(): Map<Problem, KatachiInvalidTemplateSetException> {
            fun catching(block: () -> Unit) = shouldThrow<KatachiInvalidTemplateSetException> { block() }
            var members = true
            val changing = architecture {
                "Set".templateSet {
                    template("a.B")
                    if (members) template("a.C")
                }
            }.allTemplateSets.single()
            members = false
            val dupArg = architecture {
                "Set".templateSet { template("a.B") { arg("n", "1"); arg("n", "2") } }
            }.allTemplateSets.single()
            return listOf(
                catching { architecture { "Set".templateSet { } } },
                catching {
                    architecture {
                        "Set".templateSet {
                            val w by booleanParameter(default = true)
                            if (w) template("a.B") else template("a.C")
                        }
                    }
                },
                catching {
                    architecture {
                        "Set".templateSet {
                            run { val n by stringParameter(); template("a.B") { arg("n", n) } }
                            run { val n by stringParameter(); template("a.C") { arg("n", n) } }
                        }
                    }
                },
                catching {
                    architecture {
                        @Suppress("UNUSED_VARIABLE")
                        "Set".templateSet { val n = stringParameter(); template("a.B") }
                    }
                },
                catching {
                    architecture {
                        "Set".templateSet { val onExisting by stringParameter(); template("a.B") { arg("x", onExisting) } }
                    }
                },
                catching { replayTemplateSet(dupArg, TemplateSetMode.Run(emptyMap())) },
                catching { replayTemplateSet(changing, TemplateSetMode.Run(emptyMap())) },
            ).associateBy { it.problem }
        }

        "7 つの Problem すべてが揃っている" {
            every().keys.toList() shouldContainExactly Problem.entries.toList()
        }

        "どの文面も英語の ASCII だけで、宣言位置を含み、最後の行が直し方になる" {
            for ((problem, thrown) in every()) {
                val message = thrown.message.orEmpty()

                message.all { it.code in 0x20..0x7e || it == '\n' } shouldBe true
                message shouldContain "TemplateSetExceptionMessageSpec.kt:"
                message shouldContain "\"Set\""
                message.lines().size shouldBe 3
                message.lines().last().isNotBlank() shouldBe true
                message shouldNotContain "null"
                problem shouldBe thrown.problem
            }
        }
    }
})
