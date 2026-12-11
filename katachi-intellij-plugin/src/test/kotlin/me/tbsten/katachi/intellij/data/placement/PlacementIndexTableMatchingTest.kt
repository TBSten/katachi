package me.tbsten.katachi.intellij.data.placement

import me.tbsten.katachi.intellij.presentation.entry.PlacementMatch
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.indexOf
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.patternTemplate
import me.tbsten.katachi.intellij.testing.snapshotOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Paths

/** Which templates a path matches in the placement index: roots, modules, captures and refused segments. */
class PlacementIndexTableMatchingTest : PlacementIndexTableTestBase() {
    // covers: 論点1
    @Test
    fun `ルートのディレクトリではその定義の索引に入ったテンプレートがすべて出る`() {
        // Row 21.
        val hits = indexOfFixture(android).matchesForDirectory(ROOT).map { it.template.template.template }
        assertEquals(11, hits.size)
        assertEquals(hits.distinct(), hits)
    }

    // covers: 論点1
    @Test
    fun `jvmはルートのモジュールなので接頭辞が無くcaptureを1階層ずつ決める`() {
        // Row 23-25.
        dir(
            jvm,
            "src/main/kotlin/com/example",
            Hit("api.Controller", undecided = listOf("resource", "name"), remaining = "controller/<resource>/<name>Controller.kt"),
            Hit("domain.Service", undecided = listOf("name"), remaining = "service/<name>Service.kt"),
        )
        dir(
            jvm,
            "src/main/kotlin/com/example/controller",
            Hit("api.Controller", undecided = listOf("resource", "name"), remaining = "<resource>/<name>Controller.kt"),
        )
        dir(
            jvm,
            "src/main/kotlin/com/example/controller/health",
            Hit("api.Controller", mapOf("resource" to "health"), listOf("name"), "<name>Controller.kt"),
        )
        // Row 26-29.
        file(
            jvm,
            "src/main/kotlin/com/example/controller/health/HealthController.kt",
            Hit("api.Controller", mapOf("resource" to "health", "name" to "Health")),
        )
        file(jvm, "src/main/kotlin/com/example/controller/HealthController.kt")
        file(jvm, "src/main/kotlin/com/example/service/HealthService.kt", Hit("domain.Service", mapOf("name" to "Health")))
        file(jvm, "src/main/kotlin/com/example/service/LegacyHealthCheck.kt")
    }

    // covers: 論点1
    @Test
    fun `kmpのモジュールの下は今あるモジュールごとの生成先で照合され派生の部分も残らない`() {
        // Row 30, 31.
        file(
            kmp,
            "feature/home/src/commonMain/kotlin/com/example/kmp/feature/home/component/HomeUserCard.kt",
            Hit("feature.FeatureComponent", mapOf("feature" to "home", "name" to "UserCard")),
        )
        file(kmp, "feature/home/src/commonMain/kotlin/com/example/kmp/feature/home/HomeScreen.kt")
        // Row 32.
        dir(
            kmp,
            "feature/settings/src/commonMain/kotlin/com/example/kmp/feature",
            Hit("feature.FeatureComponent", mapOf("feature" to "settings"), listOf("name"), "settings/component/Settings<name>.kt"),
        )
        // Row 33, 34.
        dir(
            kmp,
            "data/src/commonMain/kotlin/com/example/kmp/data/user",
            Hit("data.Repository.repository", undecided = listOf("name"), remaining = "<name>Repository.kt"),
            Hit("data.Repository.repositoryImpl", undecided = listOf("name"), remaining = "<name>RepositoryImpl.kt"),
        )
        file(
            kmp,
            "data/src/commonMain/kotlin/com/example/kmp/data/user/UserRepositoryImpl.kt",
            Hit("data.Repository.repositoryImpl", mapOf("name" to "User")),
        )
    }

    // covers: 論点1
    @Test
    fun `previewが失敗したテンプレートは索引に入らずcaptureの無いテンプレートは固定のパスで入る`() {
        val synthetic = "synthetic-structure"
        // Row 35: a.b.Middle (conflict) is left out.
        dir(synthetic, "src/main/kotlin/a/b", Hit("a.b.c.Deep", remaining = "c/Deep.kt"))
        // Row 36.
        dir(
            synthetic,
            "src/main/kotlin",
            Hit("AllTypes", remaining = "allTypes/AllTypes.kt"),
            Hit("Counter", remaining = "counter/Counter.kt"),
            Hit("a.Shallow", remaining = "a/Shallow.kt"),
            Hit("a.b.c.Deep", remaining = "a/b/c/Deep.kt"),
        )
        // Row 37, 38.
        file(synthetic, "src/main/kotlin/counter/Counter.kt", Hit("Counter"))
        file(synthetic, "src/main/kotlin/a/b/Anything.kt")
        // Row 39.
        dir(synthetic, "feature/home/src/main/kotlin", Hit("other.Wildcard", mapOf("feature" to "home"), listOf("name"), "<name>Screen.kt"))
    }

    // covers: 論点1
    @Test
    fun `名前の無いワイルドカードと未知の種類のテンプレートは索引に入らない`() {
        // Row 40, 41.
        val roots = indexOfFixture("arch-a").matchesForDirectory(ROOT).map { it.template.template.template }
        assertEquals(listOf("data.Repository", "domain.UseCase", "misc.NoArgs", "misc.Label"), roots)
        file("arch-a", "README.md", Hit("misc.NoArgs"))
        // Row 42.
        file("capture", "app/north/home/HomeDeep.kt", Hit("feature.Deep", mapOf("area" to "north", "feature" to "home", "name" to "Home")))
    }

    // covers: 論点1
    @Test
    fun `名前を持つ値の検査を通らない値のセグメントには当たらない`() {
        val pattern = checkNotNull(PathPattern.parse("feature/\${feature}/ui/\${screen}Screen.kt"))
        for (bad in listOf("..", ".", " a", "a ", "a.", "con", "a:b", "a*b", "")) {
            assertEquals(bad, null, pattern.matchDirectory(listOf("feature", bad)))
        }
        assertEquals(null, pattern.matchFile(listOf("feature", "x", "ui", "Screen.kt")))
        assertEquals(null, pattern.matchFile(listOf("feature", "x", "ui", " .Screen.kt")))
        assertEquals(mapOf("feature" to "日本語"), pattern.matchDirectory(listOf("feature", "日本語"))?.decided)
    }

    // covers: 論点1
    @Test
    fun `ルートの外のパスと大文字小文字が違うパスには当たらない`() {
        val index = userExampleIndex()
        assertEquals(emptyList<PlacementMatch>(), index.matchesForDirectory(Paths.get("/elsewhere/feature")))
        assertEquals(emptyList<PlacementMatch>(), index.matchesForDirectory(ROOT.resolve("Feature")))
        assertEquals(emptyList<PlacementMatch>(), index.matchesForFile(ROOT))
    }

    // covers: 論点1
    @Test
    fun `区切りを挟む2つのcaptureは左を最短で取る`() {
        val index = indexOf(snapshotOf(module(":arch"), listOf(patternTemplate("misc.Pair", "misc/\${a}-\${b}.kt"))))
        val match = index.matchesForFile(ROOT.resolve("misc/x-y-z.kt")).single()
        assertEquals(mapOf("a" to "x", "b" to "y-z"), match.decided)
    }

    // covers: 論点1
    @Test
    fun `xの値が分からない派生の部分は任意の文字列に合い隣のcaptureは空になる`() {
        val index = indexOf(snapshotOf(module(":arch"), listOf(patternTemplate("misc.Any", "src/<feature>\${name}.kt", captureNames = listOf("name")))))
        val match = index.matchesForFile(ROOT.resolve("src/HomeCard.kt")).single()
        assertEquals(mapOf("name" to ""), match.decided)
    }

    // covers: 論点1
    @Test
    fun `モジュールのcaptureの派生形はハイフンを含む名前でも変換のどれかに合う`() {
        val pattern = "feature/\${feature}/src/<feature>/<feature>\${name}.kt"
        val index = indexOf(snapshotOf(module(":arch"), listOf(patternTemplate("f.C", pattern, moduleCaptures = setOf("feature")))))
        for (dirName in listOf("fuga-piyo", "fugaPiyo", "fugapiyo")) {
            val hit = index.matchesForFile(ROOT.resolve("feature/fuga-piyo/src/$dirName/FugaPiyoX.kt"))
            assertEquals(dirName, 1, hit.size)
        }
        assertTrue(index.matchesForFile(ROOT.resolve("feature/fuga-piyo/src/other/FugaPiyoX.kt")).isEmpty())
    }
}
