package me.tbsten.katachi.intellij.uitest.pbt.authoring

import io.kotest.property.Arb
import io.kotest.property.PropTest
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.toPropTestConfig
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DefinitionSnapshot
import me.tbsten.katachi.intellij.model.TemplateModel
import me.tbsten.katachi.intellij.model.TemplateRef
import me.tbsten.katachi.intellij.model.TemplateSetModel
import me.tbsten.katachi.intellij.testing.branch
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.definitionModel
import me.tbsten.katachi.intellij.testing.definitionSnapshot
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.module
import me.tbsten.katachi.intellij.testing.roleModel
import me.tbsten.katachi.intellij.testing.stringParam
import me.tbsten.katachi.intellij.testing.template

abstract class CompletionCandidatesPropertyTestBase {
    internal val seed = System.getProperty("katachi.pbt.seed")?.toLong() ?: 20261017L

    internal val scale = System.getProperty("katachi.pbt.scale")?.toDouble() ?: 1.0

    internal val config get() = PropTest(seed = seed, iterations = (300 * scale).toInt().coerceAtLeast(1)).toPropTestConfig()
}

internal const val FILE_A = "ScreenRole.kt"

internal const val FILE_B = "RepositoryRole.kt"

internal val PARAMETER_NAMES = listOf("withState", "title", "count", "name", "kind")

internal val CAPTURE_NAMES = listOf("feature", "name", "layer")

internal data class Site(val snapshot: DefinitionSnapshot, val fileName: String, val line: Int, val spec: String)

internal class Scenario(
    val snapshots: List<DefinitionSnapshot>,
    val fileName: String,
    val line: Int,
    private val sites: List<Site>,
    private val resolved: Set<Triple<String, String, Int>>,
) {
    val resolves: (DefinitionSnapshot, DeclarationSiteRef) -> Boolean =
        { snapshot, site -> Triple(snapshot.module.gradlePath, site.fileName, site.line) in resolved }

    /** The templates a member can run: every row that is not a template set's. */
    val allTemplates: List<TemplateModel> = snapshots.flatMap { it.templates }.filter { it.set == null }.distinctBy { it.template }

    /** The rows of template sets, which sit among the templates of the list. */
    val setRows: List<TemplateModel> = snapshots.flatMap { it.templates }.filter { it.set != null }.distinctBy { it.template }

    /** The sites on the open file, in declaration order. */
    fun sitesHere(): List<Site> =
        sites.filter { it.fileName == fileName && Triple(it.snapshot.module.gradlePath, it.fileName, it.line) in resolved }

    override fun toString(): String = "Scenario(file=$fileName, line=$line, sites=${sites.map { "${it.fileName}:${it.line}->${it.spec}" }}, resolved=$resolved)"
}

internal val scenarioArb: Arb<Scenario> = arbitrary { rs ->
    val random = rs.random
    val roleNames = listOf("ui.Screen", "data.Repository", "domain.UseCase")
    val snapshots = (0 until random.nextInt(1, 3)).map { index ->
        val gradlePath = ":arch$index"
        val templates = roleNames.take(random.nextInt(1, roleNames.size + 1)).mapIndexed { n, roleName ->
            val captures = CAPTURE_NAMES.shuffled(random).take(random.nextInt(0, 3)).mapIndexed { i, name -> capture(name, module = i == 1) }
            val parameters = PARAMETER_NAMES.shuffled(random).take(random.nextInt(0, 3)).map { stringParam(it) }
            val branches = if (random.nextBoolean()) listOf(branch("kind", "A", addedParameters = PARAMETER_NAMES.shuffled(random).take(2).map { stringParam(it) })) else emptyList()
            template(roleName, parameters = parameters, branches = branches, captures = captures, id = if (n == 0) null else "t$n")
        }
        gradlePath to templates
    }
    val sites = mutableListOf<Site>()
    val built = snapshots.map { (gradlePath, templates) ->
        val roles = templates.map { template ->
            val entries = (0 until random.nextInt(1, 4)).map {
                val fileName = if (random.nextBoolean()) FILE_A else FILE_B
                val line = random.nextInt(1, 30)
                layoutEntry("src/${template.title}$it.kt").copy(template = TemplateRef(template.template, template.summary.id, null, DeclarationSiteRef(fileName, line)))
            }
            roleModel(template.roleName, *entries.toTypedArray())
        }
        val setRow = template("feature.NewFeature${gradlePath.drop(1)}", parameters = listOf(stringParam("title"))).copy(set = TemplateSetModel("NewFeature", emptyList()))
        definitionSnapshot(definitionModel(*roles.toTypedArray()), module(gradlePath)).copy(templates = templates + setRow)
    }
    for (snapshot in built) {
        for (role in snapshot.definition!!.roles) {
            for (entry in role.layout) {
                val ref = entry.template!!
                val at = ref.declaredAt!!
                sites += Site(snapshot, at.fileName, at.line, ref.specifier)
            }
        }
    }
    val resolved = sites.filter { random.nextInt(4) != 0 }.map { Triple(it.snapshot.module.gradlePath, it.fileName, it.line) }.toSet()
    Scenario(built, if (random.nextBoolean()) FILE_A else FILE_B, random.nextInt(1, 30), sites, resolved)
}
