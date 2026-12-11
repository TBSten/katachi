@file:Suppress("DEPRECATION")
package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContainExactly as shouldContainExactlyMap
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.KatachiInvalidTemplateSetException
import me.tbsten.katachi.dsl.KatachiInvalidTemplateSetException.Problem
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.TemplateSetMode
import me.tbsten.katachi.dsl.internal.replayTemplateSet

/** Replaying a template set for Run and Preview. */
class TemplateSetReplaySpec : FreeSpec({
    "Run と Preview の replay" - {
        fun declared() = architecture {
            "feature".group {
                "NewFeature".templateSet {
                    val feature by stringParameter()
                    val name by stringParameter()
                    val withState by booleanParameter(default = true)
                    template("a.Screen") {
                        arg("feature", feature)
                        arg("name", name)
                    }
                    template("a.ViewModel") {
                        arg("feature", feature)
                        arg("name", "${name}Main")
                        arg("withState", false)
                        arg("count", 3)
                        arg("kind", Problem.Empty)
                        arg("again", withState)
                    }
                }
            }
        }.allTemplateSets.single()

        "メンバごとに別の値を渡せ、型ごとの綴りで arg の表に入る" {
            val replay = replayTemplateSet(declared(), TemplateSetMode.Run(mapOf("feature" to "home", "name" to "Home")))

            replay.members.map { it.specifier } shouldContainExactly listOf("a.Screen", "a.ViewModel")
            replay.members[0].args shouldContainExactlyMap mapOf("feature" to "home", "name" to "Home")
            replay.members[1].args shouldContainExactlyMap mapOf(
                "feature" to "home",
                "name" to "HomeMain",
                "withState" to "false",
                "count" to "3",
                "kind" to "Empty",
                "again" to "true",
            )
            replay.missing shouldContainExactly emptyList<String>()
        }

        "値が無いパラメータは missing に集まり、読めない値は invalid に集まる" {
            val replay = replayTemplateSet(declared(), TemplateSetMode.Run(mapOf("withState" to "maybe")))

            replay.missing shouldContainExactly listOf("feature", "name")
            replay.invalid.keys shouldContainExactly listOf("withState")
        }

        "Preview の replay でも同じメンバが並ぶ" {
            val replay = replayTemplateSet(declared(), TemplateSetMode.Preview(mapOf("feature" to "f", "name" to "n")))

            replay.members.map { it.specifier } shouldContainExactly listOf("a.Screen", "a.ViewModel")
        }

        "isPreview は Preview のメンバの中だけ true になる" {
            val seen = mutableListOf<Boolean>()
            val set = architecture { "Set".templateSet { template("a.B") { seen += isPreview } } }
                .allTemplateSets.single()

            replayTemplateSet(set, TemplateSetMode.Run(emptyMap()))
            replayTemplateSet(set, TemplateSetMode.Preview(emptyMap()))

            seen shouldContainExactly listOf(false, true)
        }

        "同じ arg の名前を 1 つのメンバで 2 回書くと DuplicateArg になり、2 回目の行を指す" {
            val set = architecture {
                "Set".templateSet {
                    template("a.B") {
                        arg("name", "x")
                        arg("name", "y")
                    }
                }
            }.allTemplateSets.single()

            val thrown = shouldThrow<KatachiInvalidTemplateSetException> {
                replayTemplateSet(set, TemplateSetMode.Run(emptyMap()))
            }

            thrown.problem shouldBe Problem.DuplicateArg
            thrown.name shouldBe "name"
            (thrown.declaredAt.lineNumber - (thrown.firstDeclaredAt?.lineNumber ?: 0)) shouldBe 1
        }

        "宣言のときと違うメンバを書く replay は MembersChanged になる" {
            var includeSecond = true
            val set = architecture {
                "Set".templateSet {
                    template("a.B")
                    if (includeSecond) template("a.C")
                }
            }.allTemplateSets.single()
            includeSecond = false

            val thrown = shouldThrow<KatachiInvalidTemplateSetException> {
                replayTemplateSet(set, TemplateSetMode.Run(emptyMap()))
            }

            thrown.problem shouldBe Problem.MembersChanged
        }

        "メンバの外で値を読むブロックは Run でも ValueReadOutsideMember になる" {
            var readOutside = false
            val set = architecture {
                "Set".templateSet {
                    val name by stringParameter(default = "x")
                    if (readOutside) name.length
                    template("a.B") { arg("name", name) }
                }
            }.allTemplateSets.single()
            readOutside = true

            val thrown = shouldThrow<KatachiInvalidTemplateSetException> {
                replayTemplateSet(set, TemplateSetMode.Run(emptyMap()))
            }

            thrown.problem shouldBe Problem.ValueReadOutsideMember
        }
    }
})
