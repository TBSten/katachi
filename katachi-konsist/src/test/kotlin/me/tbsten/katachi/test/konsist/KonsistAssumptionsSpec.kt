package me.tbsten.katachi.test.konsist

import com.lemonappdev.konsist.api.Konsist
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.io.File
import me.tbsten.katachi.test.fixture.fixturePath
import me.tbsten.katachi.test.fixture.fixtureProject

/**
 * What katachi is allowed to assume about Konsist, measured rather than remembered.
 *
 * These are not assumptions about "Konsist" but about the one version katachi is built with. The evaluator parses each covered file on its
 * own with `KotlinFileParser.getKoFile` (9), builds the scope with `KoScopeCore`, compares counts
 * to notice files it silently lost, and reads `location` for line numbers. (1) to (5) pin the
 * directory API it used before, which is still what that parse has to agree with. When one of
 * these goes red, the evaluator is wrong rather than the test.
 */
class KonsistAssumptionsSpec : FreeSpec({
    "(1) scopeFromExternalDirectories が絶対パスのディレクトリを受け取る" {
        fixtureProject(
            "src/main/kotlin/com/example/Service.kt" to SERVICE_KT,
            "src/main/kotlin/com/example/Repository.kt" to REPOSITORY_KT,
        ) { root ->
            val scope = Konsist.scopeFromExternalDirectories(listOf(root.fixturePath("src")))

            scope.files.map { File(it.path).name }.sorted() shouldBe
                listOf("Repository.kt", "Service.kt")
        }
    }

    "(2) slice と KoPathProvider.path" - {
        "path は絶対で、fixture の下を指す" {
            fixtureProject("src/main/kotlin/com/example/Service.kt" to SERVICE_KT) { root ->
                val scope = Konsist.scopeFromExternalDirectories(listOf(root.fixturePath("src")))

                scope.files.single().path shouldBe
                    root.fixturePath("src/main/kotlin/com/example/Service.kt")
            }
        }

        "slice が path の集合でファイルを絞り込める" {
            fixtureProject(
                "src/main/kotlin/com/example/Service.kt" to SERVICE_KT,
                "src/main/kotlin/com/example/Repository.kt" to REPOSITORY_KT,
            ) { root ->
                val wanted = hashSetOf(root.fixturePath("src/main/kotlin/com/example/Service.kt"))
                val scope = Konsist.scopeFromExternalDirectories(listOf(root.fixturePath("src")))

                // The evaluator spells the comparison exactly like this: Konsist hands back the
                // OS separator, so it is normalised before being looked up in the wanted set.
                val sliced = scope.slice { File(it.path).invariantSeparatorsPath in wanted }

                sliced.files.map { it.path } shouldBe wanted.toList()
            }
        }

        "宣言からも同じ絶対パスが読める" {
            fixtureProject("src/main/kotlin/com/example/Service.kt" to SERVICE_KT) { root ->
                val scope = Konsist.scopeFromExternalDirectories(listOf(root.fixturePath("src")))

                scope.classes().single().path shouldBe
                    root.fixturePath("src/main/kotlin/com/example/Service.kt")
            }
        }
    }

    "(3) 何も無いスコープが例外にならない" - {
        "ディレクトリ集合が空" {
            Konsist.scopeFromExternalDirectories(emptyList()).files.shouldBeEmpty()
        }

        "ディレクトリはあるが Kotlin ファイルが 1 つも無い" {
            fixtureProject("docs/notes.md" to "# notes\n") { root ->
                val scope = Konsist.scopeFromExternalDirectories(listOf(root.fixturePath("docs")))

                scope.files.shouldBeEmpty()
                scope.classes().shouldBeEmpty()
            }
        }
    }

    "(4) スコープに入るファイルの種類" - {
        // Only a directory scope skips `build/`: the parse of one file, which `konsistScopeOf` uses, does not (9).
        "build/ の下の .kt は入らない" {
            fixtureProject(
                "src/Main.kt" to MAIN_KT,
                "build/generated/Generated.kt" to GENERATED_KT,
            ) { root ->
                val scope = Konsist.scopeFromExternalDirectories(listOf(root.fixturePath(".")))

                scope.files.map { File(it.path).name } shouldBe listOf("Main.kt")
            }
        }

        ".md は入らない" {
            fixtureProject("src/Main.kt" to MAIN_KT, "src/notes.md" to "# notes\n") { root ->
                val scope = Konsist.scopeFromExternalDirectories(listOf(root.fixturePath("src")))

                scope.files.map { File(it.path).name } shouldBe listOf("Main.kt")
            }
        }

        // 設計（§9 層3 の 4 番）は「.kts がスコープに入る」と書いているが、**入らない**。
        // Konsist の `File.isKotlinFile` は `name.endsWith(".kt")` ひとつで、
        // `build.gradle.kts` も `Task.kts` も `KotlinFileParser` に渡らない。
        // §7.3 の `konsistScopeOf` が `.kt` と `.kts` の両方を `wanted` に入れて件数を
        // 突き合わせると、.kts を覆った制約が必ず件数不一致になる。報告済み。
        ".kts は入らない（設計の想定と違う。ステップ7 の件数照合に効く）" {
            fixtureProject(
                "src/Main.kt" to MAIN_KT,
                "build.gradle.kts" to "plugins { }\n",
                "src/Task.kts" to "val task = 1\n",
            ) { root ->
                val scope = Konsist.scopeFromExternalDirectories(listOf(root.fixturePath(".")))

                val names = scope.files.map { File(it.path).name }
                names shouldBe listOf("Main.kt")
                names shouldNotContain "build.gradle.kts"
                names shouldNotContain "Task.kts"
            }
        }
    }

    "(5) projectPath は fixture 相対にならない" {
        fixtureProject("src/main/kotlin/com/example/Service.kt" to SERVICE_KT) { root ->
            val scope = Konsist.scopeFromExternalDirectories(listOf(root.fixturePath("src")))
            val file = scope.files.single()

            // Konsist resolves `projectPath` against a root it infers for itself -- the working
            // directory's project, which under Gradle is this repository, not the fixture. That
            // is why katachi reports `path` made relative by hand and never touches this.
            file.projectPath shouldNotBe "src/main/kotlin/com/example/Service.kt"
            file.projectPath shouldNotBe "/src/main/kotlin/com/example/Service.kt"
            file.projectPath.endsWith("/src/main/kotlin/com/example/Service.kt") shouldBe true
        }
    }
})
