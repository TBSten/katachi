package me.tbsten.katachi.test.architecture.library.integrations

import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents
import me.tbsten.katachi.test.architecture.contentFormats

fun DeclarationContainerScope.contentFormatInternalModules() = "ContentFormatInternal".role {
    title = "ファイルの中身の検査の内部 (katachi-<形式>)"
    summary = "その形式のパーサと検査。利用者には見えない実装なので、変更は katachiDiff で半分に数える"
    example("json/internal/JsonParser.kt", "行と列を持つ木に読むパーサ")
    // Declarations in an internal package are not the module's surface.
    diffWeight = 0.5
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.Json, ScopeOfImpactComponent.Yaml, ScopeOfImpactComponent.Xml, ScopeOfImpactComponent.Markdown)
    layout {
        contentFormats().forEach { format ->
            "katachi-$format" {
                mainSourceSet / kotlin / "me/tbsten/katachi/$format" / "internal" / "*".ktFile()
            }
        }
    }
    nothingPublicWithoutTheMarker()
}

private fun RoleScope.nothingPublicWithoutTheMarker() =
    "internal / private か、@InternalKatachiApi を付けた宣言だけを持つ".ktFileContent {
        `package`(matchingDirectory)

        `import`("me.tbsten.katachi.**")
        // The libraries a parser or a checker is made of. A new one is a decision written here.
        `import`("io.github.optimumcode.json.schema.*")
        `import`("kotlinx.serialization.json.*")
        `import`("it.krzeminski.snakeyaml.engine.kmp.**")
        `import`("org.intellij.markdown.**")
        // What fetches a JSON Schema from a path or a URL. Nothing else of the JDK, so that the parsers stay plain Kotlin.
        `import`("java.io.{File,IOException}")
        `import`("java.net.URI")
        `import`("java.net.http.*")
        `import`("java.time.Duration")
        fileAnnotation("OptIn(*InternalKatachiApi*)")

        allow(internal, anythingElse)
        allow(private, anythingElse)
        // Public only because another format's module calls it.
        allow(annotated("InternalKatachiApi"), anythingElse)
    }
