package me.tbsten.katachi.intellij.data.json

import java.nio.file.Paths

abstract class TemplateDescriptionJsonParserTestBase {
    internal val file = Paths.get("/work/arch/build/katachi/internalTemplatesJson/templateDescription.json")

    internal fun parse(text: String) = parseTemplateDescriptionJson(text, file)
}
