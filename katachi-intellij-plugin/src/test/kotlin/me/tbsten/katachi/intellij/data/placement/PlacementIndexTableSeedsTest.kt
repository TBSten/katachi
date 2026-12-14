package me.tbsten.katachi.intellij.data.placement

import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.FakeFileSystem
import me.tbsten.katachi.intellij.testing.indexOf
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.patternTemplate
import me.tbsten.katachi.intellij.testing.snapshotOf
import org.junit.Assert.assertEquals
import org.junit.Test

/** Several definitions in one index, seedsFor, and where a pattern's root directory is. */
class PlacementIndexTableSeedsTest : PlacementIndexTableTestBase() {
    // covers: 論点1
    @Test
    fun `2つの定義は定義の並びに続けてJSONの並びで出て同じ指定でも2件になる`() {
        val a = module(":arch-a")
        val b = module(":arch-b")
        val templates = listOf(patternTemplate("x.First", "src/\${name}.kt"), patternTemplate("x.Second", "src/\${name}.kt"))
        val index = indexOf(snapshotOf(a, templates), snapshotOf(b, templates.reversed()))
        val hits = index.matchesForFile(ROOT.resolve("src/Foo.kt")).map { it.definition.gradlePath to it.template.template.template }
        assertEquals(
            listOf(":arch-a" to "x.First", ":arch-a" to "x.Second", ":arch-b" to "x.Second", ":arch-b" to "x.First"),
            hits,
        )
    }

    // covers: 論点1
    @Test
    fun `seedsForは起点が決める値を返し合わないテンプレートには空を返す`() {
        val index = userExampleIndex()
        val id = index.matchesForFile(ROOT.resolve("feature/src/main/com/example/feature/a/ui/BScreen.kt")).single().id
        val directory = me.tbsten.katachi.intellij.presentation.entry.EntryOrigin.NewMenuDirectory(ROOT.resolve("feature/src/main/com/example/feature/a"))
        val file = me.tbsten.katachi.intellij.presentation.entry.EntryOrigin.EditorFile(ROOT.resolve("feature/src/main/com/example/feature/a/ui/BScreen.kt"))
        assertEquals(mapOf("feature" to "a"), index.seedsFor(directory, id))
        assertEquals(mapOf("feature" to "a", "screen" to "B"), index.seedsFor(file, id))
        assertEquals(emptyMap<String, String>(), index.seedsFor(directory.copy(path = ROOT.resolve("elsewhere")), id))
    }

    // covers: 論点1
    @Test
    fun `seedsForは同じ起点に当たる複数のテンプレートからそれぞれ自分の決まる値を返す`() {
        // Several templates fit one directory, each deciding a capture of its own name: switching
        // templates in the dialog must seed the new template's captures, not the first match's.
        val index = indexOf(
            snapshotOf(
                module(":arch"),
                listOf(
                    patternTemplate("ui.Screen", "feature/\${feature}/ui/\${screen}Screen.kt"),
                    patternTemplate("data.Repository", "feature/\${name}/data/\${entity}Repository.kt"),
                    patternTemplate("app.Main", "app/\${main}.kt"),
                ),
            ),
        )
        val directory = me.tbsten.katachi.intellij.presentation.entry.EntryOrigin.NewMenuDirectory(ROOT.resolve("feature/profile"))
        val byRole = index.matchesForDirectory(ROOT.resolve("feature/profile")).associate { it.template.template.roleName to it.id }
        assertEquals(setOf("ui.Screen", "data.Repository"), byRole.keys)

        assertEquals(mapOf("feature" to "profile"), index.seedsFor(directory, byRole.getValue("ui.Screen")))
        assertEquals(mapOf("name" to "profile"), index.seedsFor(directory, byRole.getValue("data.Repository")))
        val main = index.matchesForFile(ROOT.resolve("app/Main.kt")).single().id
        assertEquals(emptyMap<String, String>(), index.seedsFor(directory, main))
    }

    // covers: 論点1
    @Test
    fun `パターンの起点はwrapperかgitのある最初の上のディレクトリで無ければリンクしたルート`() {
        val fs = FakeFileSystem()
        val nested = module(":arch").copy(directory = ROOT.resolve("sample/android/arch"))
        assertEquals(ROOT, placementRootOf(nested, fs))
        fs.write(ROOT.resolve(".git"), "gitdir: x")
        assertEquals(ROOT, placementRootOf(nested, fs))
        fs.write(ROOT.resolve("sample/android/gradlew"), "")
        assertEquals(ROOT.resolve("sample/android"), placementRootOf(nested, fs))
    }
}
