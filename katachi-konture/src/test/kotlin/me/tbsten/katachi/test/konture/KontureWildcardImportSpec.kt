@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.github.baole.konture.Konture
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konture.KontureConstraintScope
import me.tbsten.katachi.konture.internal.KontureSymbolTables
import me.tbsten.katachi.konture.internal.KontureSymbolTablesKey
import me.tbsten.katachi.konture.internal.KontureSymbols
import me.tbsten.katachi.konture.konture

/** Names under two wildcard imports: which one Konture's graph resolves them to. */
class KontureWildcardImportSpec : FreeSpec({
    "2 つのワイルドカード import の下の名前" - {
        // `UserRepository` could come from either `com.example.data.*` or `com.example.domain.*`.
        // Konture picks the package that declares it, which it can only know from the symbol
        // table; the class lives in another role, so a table of the covered files alone left the
        // name unresolved and these rules green.
        val rules: List<Triple<String, String, KontureConstraintScope.() -> Unit>> = listOf(
            Triple("functions { notDependOnPackages }", "WildViewModel.load") {
                functions { should() notDependOnPackages listOf("com.example.data..") }
            },
            Triple("properties { notDependOnPackages }", "WildViewModel.repo") {
                properties { should() notDependOnPackages listOf("com.example.data..") }
            },
            Triple("classes { notReferenceClass }", "WildViewModel") {
                classes { should().notReferenceClass("com.example.data.UserRepository") }
            },
        )

        for ((spelling, declaration, rule) in rules) {
            "別の役割が宣言するクラスに解決され、$spelling が拾う" {
                wildcardProject { root ->
                    val violations = wildcardRun(root, rule = rule)

                    violations.filterIsInstance<UncheckedFileConstraint>().shouldBeEmpty()
                    violations.filterIsInstance<UnsatisfiedFileConstraint>().map { "${it.path}:${it.declaration}" }.distinct() shouldContainExactly
                        listOf("src/wild/WildViewModel.kt:$declaration")
                }
            }
        }

        for ((spelling, _, rule) in rules) {
            "どの役割も置かないディレクトリは walk が入らず記号表にも入らないので、$spelling は拾わない" {
                // `src/data` is declared by no role, so the walk reports it and goes no further: the
                // table holds what the layout check read, not whatever happens to be on disk.
                wildcardProject { root ->
                    val violations = wildcardRun(root, dataRole = false, rule = rule)

                    violations.filterIsInstance<UncheckedFileConstraint>().shouldBeEmpty()
                    violations.filterIsInstance<UnsatisfiedFileConstraint>().shouldBeEmpty()
                }
            }
        }

        "規則にかかるのは覆ったファイルだけで、記号表のために読んだ別の役割のファイルは判定されない" {
            wildcardProject { root ->
                val violations = wildcardRun(root) { classes { should().beInternal() } }

                violations.filterIsInstance<UnsatisfiedFileConstraint>().map { "${it.path}:${it.declaration}" } shouldContainExactly
                    listOf("src/wild/WildViewModel.kt:WildViewModel")
            }
        }

        for ((spelling, declaration, rule) in rules) {
            "src/test に同じ名前のクラスがあっても、main のファイルには見えないので、$spelling は拾う" {
                wildcardProject("src/test/UserRepository.kt" to TEST_USER_REPOSITORY_KT) { root ->
                    val violations = wildcardRun(root, testRole = true, rule = rule)

                    violations.filterIsInstance<UncheckedFileConstraint>().shouldBeEmpty()
                    violations.filterIsInstance<UnsatisfiedFileConstraint>().map { "${it.path}:${it.declaration}" }.distinct() shouldContainExactly
                        listOf("src/wild/WildViewModel.kt:$declaration")
                }
            }
        }

        "test のソースのファイルからは main も test も見えるので、同じ名前は決まらないままになる" {
            // The covered file is under `src/test`: both `data.UserRepository` and the test one are visible there.
            val rule: KontureConstraintScope.() -> Unit =
                { functions { should() notDependOnPackages listOf("com.example.data..") } }
            fixtureProject(
                "src/test/WildTest.kt" to WILD_VIEW_MODEL_KT.replace("com.example.wild", "com.example.wildtest"),
                "src/data/UserRepository.kt" to USER_REPOSITORY_KT,
                "src/domain/GetUser.kt" to DOMAIN_GET_USER_KT,
                "src/domain/UserRepository.kt" to TEST_USER_REPOSITORY_KT,
            ) { root ->
                val violations = architecture {
                    files = wholeTree()
                    "app".group {
                        "Root".role { layout { "gradlew".file() } }
                        "Wild".role { layout { "src/test" { "*.kt".file(); "規約".konture { rule() } } } }
                        "Data".role { layout { "src/data" / "*.kt".file(); "src/domain" / "*.kt".file() } }
                    }
                }.validate(RealFileSystem(root), FileConstraintCheck())

                violations.filterIsInstance<UnsatisfiedFileConstraint>().shouldBeEmpty()
            }
        }

        "1 回の検査で記号表は 1 つで、どの konture { } もそれを読む" {
            // A constraint evaluated first leaves an empty table in the run's memo. Had either
            // `konture { }` built a table of its own, it would know `UserRepository` and be red.
            val seed = FileConstraint { subject ->
                subject.memo(KontureSymbolTablesKey, KontureSymbolTables::class) { KontureSymbols.tablesOf(emptyList(), emptyList()) }
                emptyList()
            }
            val rule: KontureConstraintScope.() -> Unit =
                { functions { should() notDependOnPackages listOf("com.example.data..") } }
            wildcardProject("src/wild2/OtherViewModel.kt" to OTHER_VIEW_MODEL_KT) { root ->
                val unseeded = wildcardRun(root, secondRole = true, rule = rule)
                unseeded.filterIsInstance<UnsatisfiedFileConstraint>().map { "${it.path}:${it.declaration}" } shouldContainExactly listOf(
                    "src/wild/WildViewModel.kt:WildViewModel.load",
                    "src/wild2/OtherViewModel.kt:OtherViewModel.load",
                )

                val seeded = wildcardRun(root, secondRole = true, firstRole = { fileConstraint("seed", check = seed) }, rule = rule)

                seeded.filterIsInstance<UncheckedFileConstraint>().shouldBeEmpty()
                seeded.filterIsInstance<UnsatisfiedFileConstraint>().shouldBeEmpty()
            }
        }
    }
})
