package me.tbsten.katachi.intellij.ide.authoring.gutter

import com.intellij.openapi.command.WriteCommandAction
import me.tbsten.katachi.intellij.model.DefinitionErrorModel
import me.tbsten.katachi.intellij.model.DefinitionErrorPhase
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.definitionModel
import me.tbsten.katachi.intellij.testing.definitionSnapshot
import me.tbsten.katachi.intellij.testing.module

internal abstract class DefinitionGutterTestSupport : DefinitionGutterTestBase() {
    internal val templateId = TemplateId(arch, "domain.Service.service")

    internal fun openedMarks(): List<DrawnDefinitionMark> {
        writeFiles()
        openDefinition()
        readDefinition()
        return definitionMarks()
    }

    /** Types another name over the role's `"Service"`, as an edit that the definition has not been read again for. */
    internal fun renameRole(name: String) = WriteCommandAction.runWriteCommandAction(project) {
        val document = myFixture.editor.document
        val start = document.text.indexOf("Service\".role")
        document.replaceString(start, start + "Service".length, name)
    }

    internal fun definitionSnapshotOf() = definitionSnapshot(
        definitionModel(serviceRole(), projectRoot = root),
        module(":arch"),
    ).also { snapshot = it }

    internal fun rejection() = DefinitionErrorModel(
        arch, DefinitionErrorPhase.Processor, "internalDefinitionJson",
        "me.tbsten.katachi.dsl.KatachiTemplateOnWildcardException", "boom", null,
    )
}
