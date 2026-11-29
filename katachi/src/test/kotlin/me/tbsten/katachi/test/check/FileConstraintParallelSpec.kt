package me.tbsten.katachi.test.check

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.KatachiInvalidFileConstraintParallelismException
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraint
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * `FileConstraintCheck(parallelism = n)`: constraints evaluated on several threads, answered in
 * declaration order.
 *
 * What must hold is that turning it on changes nothing but the wall clock: the same violations
 * in the same order, the same `memo` sharing, the same treatment of a constraint that throws.
 * And that it stays off unless asked for, because a user's lambda need not be thread safe.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.check` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまう。
 */
class FileConstraintParallelSpec : FreeSpec({
    "既定は逐次" - {
        "引数なしで作ると parallelism は 1 で、制約は呼び出したスレッドで1つずつ走る" {
            val caller = Thread.currentThread()
            val threads = Collections.synchronizedList(mutableListOf<Thread>())
            val running = AtomicInteger()
            val overlapped = AtomicInteger()
            val observing = {
                FileConstraint {
                    if (running.incrementAndGet() > 1) overlapped.incrementAndGet()
                    threads += Thread.currentThread()
                    Thread.sleep(5)
                    running.decrementAndGet()
                    emptyList()
                }
            }
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("first", check = observing())
                                fileConstraint("second", check = observing())
                                fileConstraint("third", check = observing())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            val check = FileConstraintCheck()
            check.parallelism shouldBe 1
            arch.validate(repositoryOf { "alpha" { "A.kt"() } }, check).shouldBeEmpty()

            threads.toList() shouldBe listOf(caller, caller, caller)
            overlapped.get() shouldBe 0
        }

        "Gradle から名前で登録したときと同じく、引数なしのコンストラクタで作れる" {
            val made = FileConstraintCheck::class.java.getDeclaredConstructor().newInstance()

            made.parallelism shouldBe 1
        }

        "1 未満を渡すと、書いた行を指す KatachiInvalidFileConstraintParallelismException になる" {
            val cause = shouldThrow<KatachiInvalidFileConstraintParallelismException> {
                FileConstraintCheck(parallelism = 0)
            }

            cause.parallelism shouldBe 0
            cause.declaredAt.fileName shouldBe "FileConstraintParallelSpec.kt"
            cause.message shouldContain "FileConstraintParallelSpec.kt"
        }
    }
})
