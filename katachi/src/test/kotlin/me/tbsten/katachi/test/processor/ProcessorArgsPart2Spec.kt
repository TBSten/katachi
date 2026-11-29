package me.tbsten.katachi.test.processor

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.processor.KatachiUnknownProcessorArgException
import me.tbsten.katachi.processor.internal.checkNoUnknownArgs

/** One role in one group, so `qualifiedName` is a two-part name rather than a bare one. */
private fun oneRoleArchitecture(): Architecture = architecture {
    "domain".group { "UseCase".role { } }
}

/** Continues [ProcessorArgsSpec]. */
class ProcessorArgsPart2Spec : FreeSpec({
    "checkNoUnknownArgs" - {
        "未知キーは選ばれた processor 全部の既知キーの和集合に対して判定される" {
            // `--processor=docs,template --arg roleName=X` の再現: docs は引数を取らず、
            // template だけが roleName を知っている。
            check(
                selected = listOf("docs" to NoArgProcessor, "template" to RoleNameProcessor),
                values = mapOf("roleName" to "X"),
            )
        }

        "どの processor も知らないキーは既知キーの一覧つきで落ちる" {
            val thrown = shouldThrow<KatachiUnknownProcessorArgException> {
                check(
                    selected = listOf("template" to RoleNameProcessor),
                    values = mapOf("roleNam" to "X"),
                )
            }

            thrown.unknown shouldContain "roleNam"
            thrown.known shouldContain "roleName"
        }

        "processor が undeclaredArgNames で答えた名前は、表明なしに通る" {
            // 表明の仕組みが無くなったので、答えはそのまま run が受け付ける集合になる。
            check(
                selected = listOf("scaffold" to UndeclaredNameProcessor),
                values = mapOf("greeting" to "hi"),
            )
        }

        "processor が答えなかった名前は、これまでどおり通らない" {
            // 「何でも受け取る」ではない、というのがこの設計の要。
            val thrown = shouldThrow<KatachiUnknownProcessorArgException> {
                check(
                    selected = listOf("scaffold" to UndeclaredNameProcessor),
                    values = mapOf("greetingg" to "hi"),
                )
            }

            thrown.unknown shouldBe setOf("greetingg")
        }

        "processor の undeclaredArgNames が答えられなければ、その例外がそのまま出る" {
            // 選ばれた processor 全部に網を張らずに問い合わせる: 答えられなければ run 自体が失敗する。
            shouldThrow<IllegalStateException> {
                check(
                    selected = listOf("broken" to ThrowingUndeclaredNameProcessor),
                    values = mapOf("anything" to "x"),
                )
            }
        }

        "役割ごとの引数を名乗る processor は、その名前を通す" {
            // undeclaredArgNames の KDoc に載っている例そのもの。
            check(
                selected = listOf("annotate" to AnnotateRoles),
                values = mapOf("domain.UseCase" to "owned by the platform team"),
                architecture = oneRoleArchitecture(),
            )

            withClue("役割名そのものを返す実装だと、本物のキーのほうが誤字と呼ばれる") {
                shouldThrow<KatachiUnknownProcessorArgException> {
                    check(
                        selected = listOf("annotate" to AnnotateRoles),
                        values = mapOf("domain.Nope" to "x"),
                        architecture = oneRoleArchitecture(),
                    )
                }.unknown shouldBe setOf("domain.Nope")
            }
        }

        "docs,template を同時に選んでも通る -- template のパラメータは表明なしで通る" {
            check(
                selected = listOf("docs" to NoArgProcessor, "template" to UndeclaredNameProcessor),
                values = mapOf("greeting" to "hi"),
            )
        }
    }
})
