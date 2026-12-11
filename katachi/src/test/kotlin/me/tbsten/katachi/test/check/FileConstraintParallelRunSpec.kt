package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraint
import java.util.Collections
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** File constraints really run in parallel, and `memo` is built once across threads. */
class FileConstraintParallelRunSpec : FreeSpec({
    "本当に並列に走る" - {
        "parallelism 個の制約が同時に走り、呼び出し元のコンテキストクラスローダを引き継ぐ" {
            val barrier = CyclicBarrier(3)
            val loaders = Collections.synchronizedList(mutableListOf<ClassLoader?>())
            val threads = Collections.synchronizedSet(mutableSetOf<Thread>())
            val meeting = {
                FileConstraint {
                    threads += Thread.currentThread()
                    loaders += Thread.currentThread().contextClassLoader
                    // 逐次ならここで3者が揃わず、タイムアウトして Unchecked になる。
                    barrier.await(10, TimeUnit.SECONDS)
                    emptyList()
                }
            }
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("one", check = meeting())
                                fileConstraint("two", check = meeting())
                                fileConstraint("three", check = meeting())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }
            val callerLoader = ClassLoader.getSystemClassLoader().parent
            val caller = Thread.currentThread()
            val previous = caller.contextClassLoader
            caller.contextClassLoader = callerLoader
            val violations = try {
                arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck(parallelism = 3))
            } finally {
                caller.contextClassLoader = previous
            }

            violations.shouldBeEmpty()
            threads.size shouldBe 3
            threads.contains(caller) shouldBe false
            loaders.toList() shouldContainExactly listOf(callerLoader, callerLoader, callerLoader)
        }

        "走り終えたらワーカースレッドを残さない" {
            val workers = Collections.synchronizedSet(mutableSetOf<Thread>())
            val recording = { FileConstraint { workers += Thread.currentThread(); emptyList() } }
            val arch = twoConstraints(recording(), recording())

            arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck(parallelism = 2))

            workers.forEach { it.join(5_000) }
            workers.none { it.isAlive } shouldBe true
        }
    }

    "memo はスレッドをまたいでも1回だけ作る" - {
        "同時に同じキーを引いても create は1回で、全員が同じインスタンスを受け取る" {
            val barrier = CyclicBarrier(4)
            val created = AtomicInteger()
            val handed = Collections.synchronizedList(mutableListOf<ScratchValue>())
            val memoizing = {
                FileConstraint { subject ->
                    barrier.await(10, TimeUnit.SECONDS)
                    handed += subject.memo("scope", ScratchValue::class) {
                        created.incrementAndGet()
                        // Long enough for the other three to arrive while this one is creating.
                        Thread.sleep(50)
                        ScratchValue("once")
                    }
                    emptyList()
                }
            }
            val arch = architectureOf {
                "domain".group {
                    "UseCase".role {
                        layout {
                            "alpha" {
                                fileConstraint("a", check = memoizing())
                                fileConstraint("b", check = memoizing())
                                fileConstraint("c", check = memoizing())
                                fileConstraint("d", check = memoizing())
                                "*.kt".file()
                            }
                        }
                    }
                }
            }

            arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck(parallelism = 4)).shouldBeEmpty()

            created.get() shouldBe 1
            handed.size shouldBe 4
            handed.distinct().size shouldBe 1
        }

        "create が投げたら何も残さず、次に引いた制約は自分の create で作る" {
            val handed = mutableListOf<ScratchValue>()
            val failing = FileConstraint { subject ->
                subject.memo("scope", ScratchValue::class) { throw IllegalStateException("not now") }
                emptyList()
            }
            val succeeding = FileConstraint { subject ->
                handed += subject.memo("scope", ScratchValue::class) { ScratchValue("second") }
                emptyList()
            }
            val arch = twoConstraints(failing, succeeding)

            val violations = arch.validate(repositoryOf { "alpha" { "A.kt"() } }, FileConstraintCheck())

            violations.unchecked().single().constraintName shouldBe "first"
            handed.single().label shouldBe "second"
        }

        "別の run とは memo を共有しない" {
            val handed = mutableListOf<ScratchValue>()
            val memoizing = FileConstraint { subject ->
                handed += subject.memo("scope", ScratchValue::class) { ScratchValue("run") }
                emptyList()
            }
            val arch = twoConstraints(memoizing, silentCheck())
            val tree = repositoryOf { "alpha" { "A.kt"() } }

            arch.validate(tree, FileConstraintCheck(parallelism = 2))
            arch.validate(tree, FileConstraintCheck(parallelism = 2))

            handed.size shouldBe 2
            handed[0] shouldNotBe handed[1]
        }
    }
})
