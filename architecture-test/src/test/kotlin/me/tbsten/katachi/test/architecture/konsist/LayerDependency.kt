package me.tbsten.katachi.test.architecture.konsist

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.architecture.KoArchitectureCreator.assertArchitecture
import com.lemonappdev.konsist.api.architecture.Layer
import me.tbsten.katachi.konsist.declarations.KtFileContentScope

/**
 * Which package of `katachi` may import which, in one place.
 *
 * A role only says "imports are free" (`import()`); the order of the layers is checked once
 * here with Konsist, over the main source set of every published module, so no role repeats the ban.
 */
object LayerDependency {
    context(ktFileContentScope: KtFileContentScope)
    fun import() = with(ktFileContentScope) {
        // ktFileContent { } 内では テストせず、konsistTest でテストする
        import("**")
    }

    // Earlier layers come first. A layer may depend on itself and on earlier layers only;
    // layers in one inner list sit side by side and may import each other freely.
    private val layers: List<List<Layer>> = listOf(
        // The files directly under `me.tbsten.katachi` (annotations, exceptions) are not a layer:
        // a package pattern cannot name them without naming every subpackage too.
        listOf(Layer("Internal", "me.tbsten.katachi.internal..")),
        listOf(Layer("Util", "me.tbsten.katachi.util..")),
        listOf(Layer("Dsl", "me.tbsten.katachi.dsl..")),
        listOf(Layer("FileContent", "me.tbsten.katachi.filecontent..")),
        listOf(
            Layer("Processor", "me.tbsten.katachi.processor.."),
            Layer("Check", "me.tbsten.katachi.check.."),
            Layer("Report", "me.tbsten.katachi.report.."),
        ),
        listOf(
            Layer("Docs", "me.tbsten.katachi.docs.."),
            Layer("Diff", "me.tbsten.katachi.diff.."),
        ),
        listOf(Layer("Template", "me.tbsten.katachi.template..")),
        listOf(Layer("Resolve", "me.tbsten.katachi.resolve..")),
        listOf(Layer("Ide", "me.tbsten.katachi.ide..")),
        listOf(
            Layer("Konsist", "me.tbsten.katachi.konsist.."),
            Layer("Konture", "me.tbsten.katachi.konture.."),
        ),
        listOf(Layer("Json", "me.tbsten.katachi.json..")),
        listOf(Layer("Yaml", "me.tbsten.katachi.yaml..")),
        listOf(Layer("Xml", "me.tbsten.katachi.xml..")),
        listOf(Layer("Markdown", "me.tbsten.katachi.markdown..")),
        listOf(Layer("Script", "me.tbsten.katachi.script..")),
    )

    fun konsistTest() {
        val files = PUBLISHED_MODULES.flatMap { module ->
            val sources = "$module/src/main/kotlin"
            Konsist.scopeFromDirectory(sources).files
                // runMain writes definition-errors.json even when the entry point cannot be read,
                // so it cannot call ide through a registry.
                .filterNot { it.name == "DefinitionErrorReport" }
                .map { sources + it.path.substringAfter(sources) }
        }
        Konsist
            .scopeFromFiles(files)
            .assertArchitecture {
                layers.forEachIndexed { index, same ->
                    val later = layers.drop(index + 1).flatten()
                    same.forEach { layer ->
                        if (later.isNotEmpty()) layer.doesNotDependOn(later.toSet())
                    }
                }
            }
    }
}
