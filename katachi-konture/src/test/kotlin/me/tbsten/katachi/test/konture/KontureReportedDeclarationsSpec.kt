@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.github.baole.konture.Konture
import io.github.baole.konture.scope
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.konture.konture

/** How a Konture violation is read back: declaration names in ktFileContent's form, `@Suppress`, what is in scope and what is reported. */
class KontureReportedDeclarationsSpec : FreeSpec({
    "宣言の名前は ktFileContent と同じ形" - {
        "入れ子のクラスは外側のクラスで修飾され、パッケージは付かない" {
            val violations = kontureRun("src/Screens.kt" to SCREENS_KT) {
                classes { should().bePrivate() }
            }

            violations.rejectedSites() shouldContainExactly listOf(
                "src/Screens.kt:HomeScreen:3",
                "src/Screens.kt:HomeScreen.State:4",
                "src/Screens.kt:DetailScreen:9",
                "src/Screens.kt:DetailScreen.State:10",
            )
        }

        "同じ単純名の入れ子のクラスのメンバーは、宣言行でどちらのクラスか分かれる" {
            val violations = kontureRun("src/Screens.kt" to SCREENS_KT) {
                functions { should().beInternal() }
            }

            // Konture names both `com.example.State.render`; only the line tells them apart.
            violations.rejectedSites() shouldContainExactly listOf(
                "src/Screens.kt:HomeScreen.State.render:5",
                "src/Screens.kt:DetailScreen.State.render:11",
            )
        }

        "companion object のメンバーは Companion で修飾される" {
            val violations = kontureRun("src/User.kt" to USER_WITH_COMPANION_KT) {
                functions { should().beInternal() }
            }

            violations.rejectedSites() shouldContainExactly listOf("src/User.kt:User.Companion.create:5")
        }

        "トップレベルの関数・プロパティは名前だけ" {
            val violations = kontureRun("src/Helpers.kt" to KONTURE_SCOPE_TOP_LEVEL_KT) {
                functions { should().beInternal() }
                properties { should().beVal() }
            }

            violations.rejectedSites() shouldContainExactly listOf(
                "src/Helpers.kt:helper:3",
                "src/Helpers.kt:counter:5",
            )
        }

        "package の無いファイルでもクラスで修飾され、先頭に . が付かない" {
            val violations = kontureRun("src/Models.kt" to DEFAULT_PACKAGE_KT) {
                functions { should().beInternal() }
                properties { should().beVal() }
            }

            // Konture names them `.User.save` and `.User.id`, from an empty package and a dot.
            violations.rejectedSites() shouldContainExactly listOf(
                "src/Models.kt:User.save:3",
                "src/Models.kt:User.id:2",
            )
        }
    }

    "@Suppress" - {
        "@Suppress(\"konture:classes.rule\") を付けた宣言の違反は報告されない" {
            val violations = kontureRun(
                "src/PublicThing.kt" to PUBLIC_THING_KT,
                "src/Suppressed.kt" to SUPPRESSED_KT,
            ) {
                classes { should().beInternal() }
            }

            // The reader wrote the suppression into the code, so katachi honours it, and the
            // unsuppressed class next to it is still reported.
            violations.rejectedSites() shouldContainExactly listOf("src/PublicThing.kt:PublicThing:3")
        }
    }

    "スコープに入るもの" - {
        ".md はスコープに入らない" {
            val violations = kontureRun(
                "src/PublicThing.kt" to PUBLIC_THING_KT,
                "src/notes.md" to "# notes\n",
                declarations = listOf("*.kt", "notes.md"),
            ) {
                // Every file Konture parsed, rejected. A `.md` in the graph would show up here.
                files { should() satisfy { false } }
            }

            violations.rejectedPaths() shouldContainExactly listOf("src/PublicThing.kt")
        }

        ".kts はスコープに入らず、件数照合も壊さない" {
            val violations = kontureRun(
                "src/PublicThing.kt" to PUBLIC_THING_KT,
                "src/Task.kts" to "val task = 1\n",
                declarations = listOf("*.kt", "Task.kts"),
            ) {
                files { should() satisfy { false } }
            }

            // One rejection, not two, and no `[UncheckedFileConstraint]`: the `.kts` was covered
            // by the constraint, never handed to Konture, and never counted against it.
            violations.rejectedPaths() shouldContainExactly listOf("src/PublicThing.kt")
            violations.size shouldBe 1
        }
    }

    "報告される内容" - {
        "role と constraintName が埋まる" {
            val violations = kontureRun("src/PublicThing.kt" to PUBLIC_THING_KT) {
                classes { should().beInternal() }
            }

            val rejected = violations.filterIsInstance<UnsatisfiedFileConstraint>().single()
            rejected.path shouldBe "src/PublicThing.kt"
            rejected.declaration shouldBe "PublicThing"
            rejected.line shouldBe 3
            rejected.constraintName shouldBe "規約"
            rejected.role.qualifiedName shouldBe "domain.UseCase"
        }
    }
})
