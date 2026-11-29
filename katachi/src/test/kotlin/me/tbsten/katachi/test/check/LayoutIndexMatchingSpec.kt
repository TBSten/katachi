package me.tbsten.katachi.test.check

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.check.internal.LayoutIndex
import kotlin.random.Random

private val segmentPool = listOf(
    "home", "feature", "profile", "ui", "src", "main", "kotlin", "generated", "assets", "build",
    "gradle", "tmp", "weird", "docs", "app", "a*b.kt", "x*y", "HomeScreen.kt", "HomeViewModel.kt",
    "Other.kt", "build.gradle.kts", "settings.gradle.kts", "libs.versions.toml", "README.md",
)

/** Paths walked from [segmentPool], seeded so a failure names a path that reproduces. */
private fun randomPaths(count: Int, seed: Int): List<String> {
    val random = Random(seed)
    return List(count) {
        val depth = 1 + random.nextInt(7)
        List(depth) { segmentPool[random.nextInt(segmentPool.size)] }.joinToString("/")
    }
}

class LayoutIndexMatchingSpec : FreeSpec({
    "手で選んだパスで、線形に全パターンを当てた答えと一致する" {
        val entries = entriesOf(mixedDefinition)
        LayoutIndex(entries).shouldAgreeWith(LinearReference(entries), handPickedPaths)
    }

    "ランダムなパスでも、線形に全パターンを当てた答えと一致する" {
        val entries = entriesOf(mixedDefinition)
        LayoutIndex(entries).shouldAgreeWith(LinearReference(entries), randomPaths(count = 5_000, seed = 20260927))
    }

    "答えそのもの" - {
        val entries = entriesOf(mixedDefinition)
        val index = LayoutIndex(entries)

        "重なる役割は宣言順に全部返る" {
            index.rolesOf("home/HomeScreen.kt").map { it.name } shouldBe listOf("Screen", "ViewModel", "Open")
            index.rolesOf("home/HomeViewModel.kt").map { it.name } shouldBe listOf("ViewModel", "Open")
        }

        "claimsOn は名指しした役割が先、anyFile だけの役割が後" {
            index.claimsOn("home/HomeScreen.kt").map { it.role.name to it.path } shouldBe listOf(
                "Screen" to "home/*Screen.kt",
                "ViewModel" to "home/*.kt",
                "Open" to "home",
            )
        }

        "末尾の ** は0段にも当たる" {
            index.rolesOf("docs").map { it.name } shouldBe listOf("Literal")
            index.rolesOf("generated/Out.kt").map { it.name } shouldBe listOf("Open")
        }

        "先頭の ** はどの深さにも当たる" {
            index.rolesOf("a/b/c/assets/logo.png").map { it.name } shouldBe listOf("Open")
            index.isIgnored("x/y/build") shouldBe true
        }

        "エスケープした * は文字どおりにだけ当たる" {
            index.rolesOf("weird/a*b.kt").map { it.name } shouldBe listOf("Literal")
            index.rolesOf("weird/aXb.kt").shouldBeEmpty()
            index.rolesOf("weird/x*y/Foo.kt").map { it.name } shouldBe listOf("Literal")
            index.rolesOf("weird/xZy/Foo.kt").shouldBeEmpty()
        }

        "ワイルドカードの module キーを展開したパスに当たる" {
            index.rolesOf("feature/profile/src/main/kotlin/a/Foo.kt").map { it.name } shouldBe listOf("Feature")
            index.isKnown("feature/profile/src/main") shouldBe true
        }

        "どの役割も宣言していないファイルは空" {
            index.rolesOf("README.md").shouldBeEmpty()
            index.rolesOf("feature/profile/README.md").shouldBeEmpty()
        }
    }

    "先頭に ** の無い定義では、宣言の外のディレクトリは known にならない" {
        val index = LayoutIndex(
            entriesOf {
                "modules".group {
                    "Feature".role { layout { "feature/*" { "src" / "main" / "*.kt".file() } } }
                }
            },
        )
        index.isKnown("feature") shouldBe true
        index.isKnown("feature/profile/src/main") shouldBe true
        index.isKnown("feature/profile/other") shouldBe false
        index.isKnown("other") shouldBe false
    }

    "役割が1つも無い定義では何にも当たらない" {
        val index = LayoutIndex(emptyList())
        index.rolesOf("a/b.kt").shouldBeEmpty()
        index.isKnown("a") shouldBe false
        index.isIgnored("a") shouldBe false
    }
})
