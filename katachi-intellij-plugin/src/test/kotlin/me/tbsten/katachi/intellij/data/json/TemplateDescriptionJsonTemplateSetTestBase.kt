package me.tbsten.katachi.intellij.data.json

import me.tbsten.katachi.intellij.model.SetArgModel
import me.tbsten.katachi.intellij.model.TemplateModel
import me.tbsten.katachi.intellij.testing.ContractFixtures
import java.nio.file.Paths

abstract class TemplateDescriptionJsonTemplateSetTestBase {
    internal val rows = ContractFixtures.templates("synthetic-template-set")

    internal val sets = rows.filter { it.set != null }

    internal val moduleRows = ContractFixtures.templates(MODULE_TEMPLATE_SET)

    internal fun row(specifier: String): TemplateModel = rows.single { it.template == specifier }

    internal fun moduleRow(specifier: String): TemplateModel = moduleRows.single { it.template == specifier }

    internal fun parse(json: String) = parseTemplateDescriptionJson(json, Paths.get("/inline.json"))

    internal fun capture(name: String, value: String, parameter: String?) = SetArgModel(name, true, value, parameter)

    internal fun moduleSetJson(args: String): String {
        val file = """{"pattern":"feature/${'$'}{feature}/${'$'}{name}Page.kt","fileName":"${'$'}{name}Page.kt","path":null,"captures":["feature","name"],"parameters":[],"content":""}"""
        return """{"templates":[],"details":[],
            "modulePlacements":[{"template":"m.M","modulePattern":":feature:*","captureNames":["feature"],"modules":[
              {"values":["home"],"modulePath":":feature:home","directory":"feature/home","path":"feature/home/${'$'}{name}Page.kt"}]}],
            "templateSets":[{"templateSet":"S","name":"S","title":"S","summary":null,"groupName":null,"parameterNames":["module","title"],"members":["m.M"],"conflict":false}],
            "templateSetDetails":[{"templateSet":"S","name":"S","title":"S","summary":null,"groupName":null,
              "parameters":[],
              "members":[{"template":"m.M","title":"M","args":[$args],"files":[$file]}],
              "exampleCommand":"x"}]}"""
    }

    internal fun arg(name: String, value: String, parameter: String?) =
        """{"name":"$name","kind":"Capture","previewValue":"$value","parameter":${parameter?.let { "\"$it\"" } ?: "null"}}"""
}

internal const val MODULE_TEMPLATE_SET = "handwritten-module-template-set"
