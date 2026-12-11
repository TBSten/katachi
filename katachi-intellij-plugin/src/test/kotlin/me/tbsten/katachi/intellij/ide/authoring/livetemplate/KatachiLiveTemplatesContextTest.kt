package me.tbsten.katachi.intellij.ide.authoring.livetemplate

import com.intellij.codeInsight.template.impl.TemplateSettings
import com.intellij.openapi.actionSystem.IdeActions

/** Where live templates are offered, and how they are described. */
internal class KatachiLiveTemplatesContextTest : KatachiLiveTemplatesTestBase() {
    fun `test 関数の中では展開しない`() {
        myFixture.configureByText("ServiceRole.kt", "package com.example\n\nfun f() {\n    <caret>\n}\n")
        myFixture.type("katachirole")
        myFixture.performEditorAction(IdeActions.ACTION_EXPAND_LIVE_TEMPLATE_BY_TAB)

        assertFalse(myFixture.editor.document.text, myFixture.editor.document.text.contains(".role {"))
    }

    fun `test どのテンプレートにも katachi グループの日本語と英語の説明がある`() {
        val templates = TemplateSettings.getInstance().templates.filter { it.groupName == "katachi" }

        assertEquals(
            setOf(
                "katachirole", "katachigroup", "katachiarchitecture", "katachifilecontent", "katachitemplate",
                "katachitest", "katachitemplateset", "katachikonsist",
            ),
            templates.map { it.key }.toSet(),
        )
        templates.forEach { assertTrue("${it.key}: ${it.description}", it.description.orEmpty().startsWith("katachi: ")) }
    }
}
