package me.tbsten.katachi.test.processor

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.kotlin.ktsFile
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.processor.internal.withArgs
import me.tbsten.katachi.processor.process
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.layoutArchitecture
import me.tbsten.katachi.test.check.repositoryOf
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/** Wildcard directories in ArchitectureProcessContext, and contexts derived with withArgs. */
class ArchitectureProcessContextWildcardSpec : FreeSpec({
    "ワイルドカードのディレクトリ" - {
        // declaredEntries は宣言だけを読む（ファイルシステムに触らない）ので、
        // "feature/*" が何ディレクトリに化けるかを知りようがない。知りようがないことと
        // 「1つも無い」ことは別なので、展開せずパターン1件として残す。filesOf は実際に
        // 歩くので展開後が見える。この食い違いは仕様であって、KDoc の1段落だけに
        // 任せておくと次の誰かが黙って壊す。
        val definition = architectureOf {
            "feature".group { "Module".role { layout { "feature/*" { "build.gradle".ktsFile() } } } }
        }
        val patternEntries = listOf(
            "feature",
            "feature/*",
            "feature/*/build.gradle.kts",
        )
        val tree = repositoryOf {
            "feature" {
                "home" { "build.gradle.kts"() }
                "settings" { "build.gradle.kts"() }
            }
        }

        "同じモデルの declaredEntries にはパターン1件として現れ、filesOf には展開されて現れる" {
            // 1つの Context から両方を読む。別々に process すると「モデルが2つある
            // から答えが違う」と読めてしまう。
            val (declared, walked) = definition.process(tree) { context ->
                context.declaredEntries.map { it.path } to context.filesOf(context.roles.single())
            }

            declared shouldBe patternEntries
            walked shouldBe listOf(
                "feature/home/build.gradle.kts",
                "feature/settings/build.gradle.kts",
            )
        }

        "実在するディレクトリが何個あっても declaredEntries は変わらない" {
            // 実在数だけ展開してしまう実装との差はここに出る。パターンのままなら、
            // ディレクトリを増やしても減らしても宣言の見え方は1件のまま動かない。
            fun declaredPathsWith(vararg modules: String): List<String> = definition.process(
                repositoryOf { modules.forEach { name -> "feature/$name/build.gradle.kts"() } },
            ) { context -> context.declaredEntries.map { it.path } }

            declaredPathsWith("home") shouldBe patternEntries
            declaredPathsWith("home", "settings", "search") shouldBe patternEntries
            declaredPathsWith() shouldBe patternEntries
        }

        "ワイルドカードのディレクトリを読んでもファイルシステムには触らない" {
            // パターンのまま残すのにディレクトリ一覧は要らない、が守りたい性質。実在
            // ディレクトリを数えに行く実装に戻したらここで落ちる。
            definition.process(ForbiddenFileSystem) { context ->
                context.declaredEntries.map { it.path }
            } shouldBe patternEntries
        }

        "ワイルドカードを含まないキーなら declaredEntries にも現れる" {
            // パターンのまま残るのはワイルドカードのときだけ、という線引きの固定。
            // ディレクトリを名指しするキーは、どこに置かれるかを宣言だけで答えられる。
            val literal = architectureOf {
                "feature".group { "Module".role { layout { "feature/home" { "build.gradle".ktsFile() } } } }
            }

            literal.process(tree) { context -> context.declaredEntries.map { it.path } } shouldBe
                listOf(
                    "feature",
                    "feature/home",
                    "feature/home/build.gradle.kts",
                )
        }
    }

    "withArgs で派生した Context" - {
        "元の Context と走査を共有する（filesOf を両方から呼んでも1回）" {
            val definition = layoutArchitecture { "core" / "*.kt".file() }

            fun listCallsWhenDerived(derivations: Int): Int {
                val tree = CountingFileSystem(repositoryOf { "core" { "App.kt"(); "Main.kt"() } })
                definition.process(tree) { context ->
                    val role = context.roles.single()
                    context.filesOf(role)
                    repeat(derivations) { context.withArgs(Unit).filesOf(role) }
                }
                return tree.listCalls
            }

            listCallsWhenDerived(derivations = 3) shouldBe listCallsWhenDerived(derivations = 0)
        }
    }
})
