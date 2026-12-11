package me.tbsten.katachi.test.template

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContainExactly
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.processor.internal.RealArchitectureProcessContext
import me.tbsten.katachi.template.GenerateCodeFromTemplate
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/** undeclaredArgNames for several templates. */
class TemplateMultipleArgNamesSpec : FreeSpec({
    "undeclaredArgNames は選んだ全テンプレートの名前を返す" {
        val context = RealArchitectureProcessContext(
            architecture = repositoryPair,
            args = Unit,
            fileSystem = ForbiddenFileSystem,
            rawArgs = mapOf("template" to "data.Repository.repository,data.Repository.repositoryImpl", "name" to "User"),
        )
        // "name" は両方のテンプレートで共有される唯一の capture。
        GenerateCodeFromTemplate.undeclaredArgNames(context) shouldContainExactly setOf("name")
    }
})
