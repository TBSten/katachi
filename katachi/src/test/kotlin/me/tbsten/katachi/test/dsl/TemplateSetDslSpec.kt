
@file:Suppress("DEPRECATION")
package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.DeclarationKind
import me.tbsten.katachi.dsl.KatachiDuplicateDeclarationException
import me.tbsten.katachi.dsl.KatachiInvalidIdentifierException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.gradle

/** Declares "dup" as a [kind], whichever of the three declarations that is. */
private fun me.tbsten.katachi.dsl.GroupScope.declareDup(kind: DeclarationKind) {
    when (kind) {
        DeclarationKind.Group -> "dup".group { }
        DeclarationKind.Role -> "dup".role { }
        else -> "dup".templateSet { template("A") }
    }
}

class TemplateSetDslSpec : FreeSpec({
    "宣言" - {
        "直下と group の中と gradle の中に書いた組が、直下、group の順で allTemplateSets に入る" {
            val arch = architecture {
                "feature".group {
                    "NewFeature".templateSet { template("feature.A") }
                }
                "Root".templateSet { template("A") }
                gradle {
                    "FromGradle".templateSet { template("A") }
                }
            }

            // gradle { } declares into its own "Gradle" group, which comes after the groups written before it.
            arch.allTemplateSets.map { it.specifier } shouldContainExactly
                listOf("Root", "feature.NewFeature", "Gradle.FromGradle")
        }

        "完全な指定は group の中なら group の修飾名つき、直下なら名前だけ" {
            val arch = architecture {
                "feature".group {
                    "model".group { "Deep".templateSet { template("A") } }
                    "NewFeature".templateSet { template("A") }
                }
                "Root".templateSet { template("A") }
            }

            arch.allTemplateSets.map { it.specifier } shouldContainExactly
                listOf("Root", "feature.NewFeature", "feature.model.Deep")
        }

        "外側のブロックは宣言の時点で 1 回だけ走り、template の内側は走らない" {
            var outer = 0
            var inner = 0

            architecture {
                "Set".templateSet {
                    outer++
                    template("A") { inner++ }
                    template("B") { inner++ }
                }
            }

            outer shouldBe 1
            inner shouldBe 0
        }

        "title と summary とパラメータとメンバの並びを宣言が持つ" {
            val arch = architecture {
                "Set".templateSet {
                    title = "A set"
                    summary = "Generates two files"
                    val name by stringParameter()
                    val withTest by booleanParameter(default = true)
                    template("a.B") { arg("name", name) }
                    template("a.C") { arg("withTest", withTest) }
                }
            }

            val set = arch.allTemplateSets.single()
            set.title shouldBe "A set"
            set.summary shouldBe "Generates two files"
            set.parameters.map { it.name } shouldContainExactly listOf("name", "withTest")
            set.parameters.map { it.default } shouldContainExactly listOf(null, true)
            set.members.map { it.specifier } shouldContainExactly listOf("a.B", "a.C")
        }

        "template の block を省いたメンバも宣言できる" {
            val arch = architecture { "Set".templateSet { template("a.B") } }

            arch.allTemplateSets.single().members.map { it.specifier } shouldContainExactly listOf("a.B")
        }
    }

    "名前の規則と重複" - {
        "識別子でない名前は DeclarationKind.TemplateSet の KatachiInvalidIdentifierException になる" {
            val thrown = shouldThrow<KatachiInvalidIdentifierException> {
                architecture { "new feature".templateSet { template("A") } }
            }

            thrown.kind shouldBe DeclarationKind.TemplateSet
            thrown.name shouldBe "new feature"
            thrown.message shouldContain "Invalid template set name"
        }

        "group と role と templateSet の同名は、種類の組み合わせ 3x3 の全部で重複になる" {
            val kinds = listOf(DeclarationKind.Group, DeclarationKind.Role, DeclarationKind.TemplateSet)

            for (first in kinds) for (second in kinds) {
                val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
                    architecture {
                        "x".group {
                            declareDup(first)
                            declareDup(second)
                        }
                    }
                }

                thrown.name shouldBe "dup"
                thrown.firstKind shouldBe first
                thrown.kind shouldBe second
                thrown.scope shouldBe "group \"x\""
            }
        }

        "種類が違う重複の文面に、先の種類と後の種類の両方の label が出る" {
            val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
                architecture {
                    "dup".role { }
                    "dup".templateSet { template("A") }
                }
            }

            thrown.message shouldContain "A role of that name was already declared"
            thrown.message shouldContain "A role and a template set in the root of architecture { } " +
                "would both be referred to as \"dup\". Rename one of them."
        }

        "同じ種類の templateSet の重複は templateSet の一意性の規則を言う" {
            val thrown = shouldThrow<KatachiDuplicateDeclarationException> {
                architecture {
                    "dup".templateSet { template("A") }
                    "dup".templateSet { template("A") }
                }
            }

            thrown.message shouldContain "Template set names must be unique"
        }

        "別の group でなら同じ名前の templateSet を宣言できる" {
            val arch = architecture {
                "a".group { "Set".templateSet { template("X") } }
                "b".group { "Set".templateSet { template("X") } }
            }

            arch.allTemplateSets.map { it.specifier } shouldContainExactly listOf("a.Set", "b.Set")
        }
    }
})
