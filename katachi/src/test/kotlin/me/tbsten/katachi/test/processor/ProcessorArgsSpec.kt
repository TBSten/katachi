package me.tbsten.katachi.test.processor

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import me.tbsten.katachi.processor.ArchitectureProcessorNoArg
import me.tbsten.katachi.processor.KatachiInvalidProcessorArgException
import me.tbsten.katachi.processor.KatachiUnsupportedProcessorArgException
import me.tbsten.katachi.processor.decodeFromStringMap
import me.tbsten.katachi.processor.internal.checkNoUnknownArgs

class ProcessorArgsSpec : FreeSpec({
    "decodeFromStringMap" - {
        "@Serializable な Args が Map<String, String> からデコードできる" {
            decodeFromStringMap(
                BasicArgs.serializer(),
                mapOf("name" to "GetUser", "count" to "2", "dryRun" to "true", "kind" to "B"),
            ) shouldBe BasicArgs(name = "GetUser", count = 2, dryRun = true, kind = Kind.B)
        }

        "enum が読めないときは、受け付ける綴りを並べる" {
            // 大文字小文字は合わせてもらう。合わせ先が書いていないのが問題だった。
            val thrown = shouldThrow<KatachiInvalidProcessorArgException> {
                decodeFromStringMap(BasicArgs.serializer(), mapOf("name" to "X", "kind" to "b"))
            }

            thrown.message.shouldNotBeNull() shouldContain "Accepted values: A, B."
        }

        "値にカンマが入っていても String で受ければ分割されない" {
            decodeFromStringMap(StringArgs.serializer(), mapOf("value" to "a,b")) shouldBe
                StringArgs("a,b")
        }

        "List<String> で受けるとカンマで分割される" {
            decodeFromStringMap(ListArgs.serializer(), mapOf("tags" to "a,b")).tags shouldBe
                listOf("a", "b")
        }

        "Set<String> で受けるとカンマで分割される" {
            decodeFromStringMap(SetArgs.serializer(), mapOf("tags" to "a,b")).tags shouldBe
                setOf("a", "b")
        }

        "List<Int> の要素も型どおりに読まれる" {
            decodeFromStringMap(IntListArgs.serializer(), mapOf("values" to "1,2,3")).values shouldBe
                listOf(1, 2, 3)
        }

        "key= は空のコレクションになる" {
            decodeFromStringMap(ListArgs.serializer(), mapOf("tags" to "")).tags shouldBe emptyList()
        }

        "省略したフィールドはデフォルト値になる" {
            decodeFromStringMap(BasicArgs.serializer(), mapOf("name" to "GetUser")) shouldBe
                BasicArgs(name = "GetUser")
        }

        "デフォルト値の無いフィールドを省略すると、何が足りないか分かるエラーになる" {
            val thrown = shouldThrow<KatachiInvalidProcessorArgException> {
                decodeFromStringMap(RequiredArgs.serializer(), emptyMap())
            }

            thrown.message.shouldNotBeNull() shouldContain "roleName"
        }

        "数値として読めない値は KatachiInvalidProcessorArgException になる" {
            shouldThrow<KatachiInvalidProcessorArgException> {
                decodeFromStringMap(IntArgs.serializer(), mapOf("count" to "abc"))
            }
        }

        "Map 型のフィールドを持つ Args は KatachiUnsupportedProcessorArgException になる" {
            val thrown = shouldThrow<KatachiUnsupportedProcessorArgException> {
                decodeFromStringMap(MapArgs.serializer(), mapOf("labels" to "a=1"))
            }

            thrown.message.shouldNotBeNull() shouldContain "Map"
        }

        "ネストした @Serializable を持つ Args も KatachiUnsupportedProcessorArgException になる" {
            // "inner" というキーがあって初めて decodeElementIndex がその要素を見つけ、
            // beginStructure がネストした構造として呼ばれる。無ければデフォルト値
            // Inner() が使われ、ネストの分岐を一切通らない。
            shouldThrow<KatachiUnsupportedProcessorArgException> {
                decodeFromStringMap(NestedArgs.serializer(), mapOf("name" to "X", "inner" to "y"))
            }
        }

        "別の processor 宛てのキーが混ざっていても decodeFromStringMap は落ちない" {
            decodeFromStringMap(
                BasicArgs.serializer(),
                mapOf("name" to "GetUser", "somethingElse" to "ignored"),
            ) shouldBe BasicArgs(name = "GetUser")
        }

        "Unit.serializer() を --arg 無しでデコードすると Unit になる（ArchitectureProcessorNoArg の経路）" {
            decodeFromStringMap(Unit.serializer(), emptyMap()) shouldBe Unit
        }

        "Unit.serializer() は他の processor 宛てのキーが混ざっていても素通りする" {
            // 未知キー判定は checkNoUnknownArgs の仕事であって、decodeFromStringMap は関知しない。
            decodeFromStringMap(Unit.serializer(), mapOf("roleName" to "GetUser")) shouldBe Unit
        }
    }
})
