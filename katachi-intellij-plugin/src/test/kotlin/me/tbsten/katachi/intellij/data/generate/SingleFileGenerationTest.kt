package me.tbsten.katachi.intellij.data.generate

import me.tbsten.katachi.intellij.data.placement.EmptyFileRule
import me.tbsten.katachi.intellij.model.LoadFailure
import me.tbsten.katachi.intellij.presentation.entry.LedgerEntry
import me.tbsten.katachi.intellij.testing.underRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The flow of a generation from an entry over fakes (plan chapter 1 "生成の流れ", decisions 1, 2, 11–14, 18):
 * the order of its steps, what it writes first, when it refuses and how it fails.
 */
class SingleFileGenerationTest : SingleFileGenerationTestBase() {
    // covers: 論点16
    @Test
    fun `仮のファイルを書いてから JSON を作り直しその後に生成する`() {
        val result = run()

        assertEquals(listOf("mkdirs", "provisional", "json", "gradle", "refresh", "reload"), effects.log)
        assertEquals(SingleFileGenerationResult.Generated(listOf(target)), result)
        assertEquals(generated, fs.readText(target))
        assertEquals(LedgerEntry.Succeeded(controller.id), ledger.entryOf(target))
        assertEquals(target, catalog.ownWrites.last())
        assertTrue(catalog.ownWrites.toString(), target.parent in catalog.ownWrites)
    }

    // covers: 論点2
    @Test
    fun `生成は選んだテンプレート1つと onExisting=overwrite で走らせる`() {
        run()

        val invocation = runner.requests.single().tasks.single()
        assertEquals(":arch-a:katachiTemplate", invocation.taskPath)
        assertEquals(listOf("template" to "api.Controller", "onExisting" to "overwrite", "resource" to "user", "name" to "User"), invocation.args)
    }

    // covers: 論点16
    @Test
    fun `仮の中身は拡張子のコメントで案内と実際のコマンドを書きパッケージ名はソースルートから`() {
        effects.packages = mapOf(target.parent to "com.example.controller.user")
        build = { failure }

        run()

        val text = effects.documents.getValue(target)
        assertTrue(text, text.startsWith("package com.example.controller.user\n\n// katachi: generating this file from the template コントローラ\n"))
        assertTrue(text, text.contains("// ./gradlew :arch-a:katachiTemplate --arg template=api.Controller --arg onExisting=overwrite --arg resource=user --arg name=User\n"))
        assertTrue(EmptyFileRule.isEmpty(text, "UserController.kt"))
    }

    // covers: 論点16
    @Test
    fun `コメントを書けない拡張子の仮の中身は空で、書ける拡張子はそのコメントだけ`() {
        val expected = mapOf("json" to null, "properties" to "# ", "xml" to "<!-- ", "java" to "// ", "txt" to null)
        for ((extension, marker) in expected) {
            val to = underRoot("src/main/kotlin/com/example/controller/user/User.$extension")
            reloaded = { GenerationCatalogReload.Failed(LoadFailure.Cancelled) }

            run(request(to))

            val text = fs.readText(to) ?: throw AssertionError("not written: $to")
            if (marker == null) {
                assertEquals(extension, "", text)
            } else {
                assertTrue("$extension: $text", text.lines().filter { it.isNotEmpty() }.all { it.startsWith(marker) })
                assertTrue(extension, EmptyFileRule.isEmpty(text, to.fileName.toString()))
            }
        }
    }

    // covers: 論点16
    @Test
    fun `ソースルートの外では package 行を書かない`() {
        build = { failure }

        run()

        assertFalse(effects.documents.getValue(target).contains("package"))
    }

    // covers: 論点6
    @Test
    fun `中身のあるファイルには何も書かずに断る`() {
        fs.write(target, "class UserController\n")

        val result = run()

        assertEquals(SingleFileGenerationResult.Refused(EntryGenerationRefusal.TargetHasContent(target)), result)
        assertEquals(emptyList<String>(), effects.log)
        assertEquals("class UserController\n", fs.readText(target))
    }

    // covers: 論点6
    @Test
    fun `空のファイルに未保存で class A を打った状態では未保存の中身を見て断る`() {
        fs.write(target, "")
        effects.typeUnsaved(target, "class A")

        val result = run()

        assertEquals(SingleFileGenerationResult.Refused(EntryGenerationRefusal.TargetHasContent(target)), result)
        assertEquals("", fs.readText(target))
        assertTrue(runner.requests.isEmpty())
    }

    // covers: 論点6
    @Test
    fun `空のファイルの未保存の編集がコメントだけなら保存してから仮のファイルを書く`() {
        fs.write(target, "")
        effects.typeUnsaved(target, "// todo\n")

        run()

        assertEquals(listOf("saveDocument", "mkdirs", "provisional", "json", "gradle", "refresh", "reload"), effects.log)
    }

    // covers: 論点16
    @Test
    fun `JSON の作り直しの間に仮の中身が外から書き換えられたら Gradle を走らせない`() {
        reloaded = { fs.write(target, "class Other\n"); reloadedWith(rows) }

        val result = run()

        assertEquals(SingleFileGenerationResult.Failed(EntryGenerationFailure.ChangedMeanwhile(target)), result)
        assertTrue(runner.requests.isEmpty())
        assertEquals("class Other\n", fs.readText(target))
        assertEquals(listOf(EntryGenerationFailure.ChangedMeanwhile(target)), effects.failures)
    }

    // covers: 論点16
    @Test
    fun `JSON の作り直しの間に仮のファイルを未保存で編集したら Gradle を走らせない`() {
        reloaded = { effects.typeUnsaved(target, effects.documents.getValue(target) + "class Typed\n"); reloadedWith(rows) }

        val result = run()

        assertEquals(SingleFileGenerationResult.Failed(EntryGenerationFailure.ChangedMeanwhile(target)), result)
        assertTrue(runner.requests.isEmpty())
    }

    @Test
    fun `作り直した一覧にテンプレートが無ければ失敗の理由を出す`() {
        reloaded = { reloadedWith(rows - controller) }

        val result = run()

        assertEquals(SingleFileGenerationResult.Failed(EntryGenerationFailure.TemplateGone), result)
        assertTrue(runner.requests.isEmpty())
        assertEquals(listOf<EntryGenerationFailure>(EntryGenerationFailure.TemplateGone), effects.failures)
    }
}
