package me.tbsten.katachi.intellij.ide.gutter

import com.intellij.codeInsight.daemon.LineMarkerProviders
import com.intellij.lang.Language
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import me.tbsten.katachi.intellij.data.sarif.parseSarifJson
import me.tbsten.katachi.intellij.ide.gutter.annotator.AnnotatorTestBase
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DefinitionSnapshot
import me.tbsten.katachi.intellij.model.KatachiCapability
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.model.ViolationModel
import me.tbsten.katachi.intellij.model.ViolationsState
import me.tbsten.katachi.intellij.testing.DEFINITION_INSTANT
import me.tbsten.katachi.intellij.testing.DefinitionFixtures
import org.jetbrains.kotlin.psi.KtFile
import java.nio.file.Files
import java.nio.file.Path

/**
 * V3 of the gutter's P5: what the gutter shows for the real `definition.json` of each sample (`contract/definition/real-*-definition.json`,
 * taken by the foundation's stage 4) and the real source files of that sample (copied to `contract/gutter/sources/<sample>/`), written
 * as a text golden (`contract/gutter/<sample>.txt`) and compared.
 *
 * Everything between the JSON and the text is the plugin's own: the definition is parsed by the real parser, [DefinitionLookup]
 * answers, the real PSI and line marker providers draw, and the real menu lists its rows. Only the edges are fakes (the state of the
 * definition is fixed to `Ready`, the platform actions are recording stand-ins). For each file the golden holds the roles, each ◆
 * (line, tooltip), the line of the `ktFileContent { }` its tooltip names (read from the sample's own `*Role.kt`), the rows of the
 * menu, and, for sample/jvm, the annotations of the SARIF of a check that found violations.
 *
 * Taking the goldens again after the sample, the definition or the gutter changed:
 *
 * ```
 * ./gradlew -p katachi-intellij-plugin test --tests '*RealDefinitionGutterTest*' -Dkatachi.gutter.golden.update=true
 * ```
 *
 * Read the diff before it goes in: a changed ◆ is a decision, not noise. Taking the sources again (the sample's files moved) is
 * `contract/gutter/sources/<sample>/<relative path>` copied from `sample/<sample>/` for every file the definition's `matchedFiles`
 * lists (the extensions the gutter reads: kt, kts, md, properties, toml, xml, txt, conf, json, pro) and every file the SARIF names;
 * fixtures of the definition and SARIF are taken as the doc of `RealDefinitionContractTest` says.
 */
internal class RealDefinitionGutterTest : AnnotatorTestBase() {
    private lateinit var fileProvider: KatachiFileLineMarkerProvider
    private lateinit var service: LookupDefinitionService
    private lateinit var root: Path
    private val goldenChecks get() = GutterGoldenChecks(service)

    override fun setUp() {
        super.setUp()
        fileProvider = KatachiFileLineMarkerProvider { ports() }
        LineMarkerProviders.getInstance().addExplicitExtension(Language.ANY, fileProvider, testRootDisposable)
        actions[GutterMenu.RUN_CHECK] = RecordingAction("Run the check")
        actions[GutterMenu.REFRESH] = RecordingAction("Reload Definition")
    }

    /** The ports of the base, but the definition is the one over the real JSON. */
    override fun ports(): GutterPorts {
        val base = super.ports()
        if (!::service.isInitialized) return base
        return GutterPorts(base.hasDefinitionModule, { service }, base.violations, base.fileState, base.effects, base.seeds, base.action, base.notify, base.settings)
    }

    fun `test sample jvm の実 definition json で 各ファイルの ◆ とメニューと違反の下線が golden のとおりになる`() = checkGolden("jvm", violationsSarif = "real-jvm-violations-sarif", cleanSarif = "real-jvm-clean-sarif")

    fun `test sample android の実 definition json で 各ファイルの ◆ とメニューが golden のとおりになる`() = checkGolden("android")

    fun `test sample kmp の実 definition json で 各ファイルの ◆ とメニューが golden のとおりになる`() = checkGolden("kmp")

    private fun checkGolden(sample: String, violationsSarif: String? = null, cleanSarif: String? = null) {
        enter(sample)
        val problems = mutableListOf<String>()
        val text = buildString {
            val files = GutterSources.files(sample)
            val blocks = files.map { relative -> blockOf(sample, relative, problems) }
            appendLine("# gutter golden: sample/$sample")
            appendLine("# definition: contract/definition/real-$sample-definition.json, sources: contract/gutter/sources/$sample/ (copies of the sample's files)")
            appendLine("# update: ./gradlew -p katachi-intellij-plugin test --tests '*RealDefinitionGutterTest*' -Dkatachi.gutter.golden.update=true")
            appendLine("# files: ${files.size}, with a ◆: ${blocks.count { it.marks > 0 }}, ◆: ${blocks.sumOf { it.marks }}")
            blocks.forEach { appendLine(); append(it.text) }
            appendLine()
            append(annotationSection(sample, violationsSarif, cleanSarif, files, problems))
        }
        assertEquals("what a user would call wrong in the golden (a site that does not resolve, a rule outside any ktFileContent, a menu row that cannot be chosen)", emptyList<String>(), problems)
        GoldenFile.verify(GutterSources.goldenFile(sample), text, "build/gutter-golden-actual/$sample.txt")
    }

    // --- the world ---

    /** The sample's sources on disk under a project root the files are found from, and the service over its definition. */
    private fun enter(sample: String) {
        useLocalFiles()
        root = lightPath("x").parent
        GutterSources.copyTo(sample, root)
        val rootFile = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(root) ?: error("$root was not found after it was written")
        VfsUtil.markDirtyAndRefresh(false, true, true, rootFile)
        val parsed = DefinitionFixtures.parsed("real-$sample-definition")
        val module = KatachiModule(":architecture-test", root.resolve("architecture-test"), root, sample, setOf(KatachiCapability.Definition))
        val snapshot = DefinitionSnapshot(module, parsed.definition.copy(projectRoot = root), parsed.templates, parsed.definition.katachiVersion, DEFINITION_INSTANT)
        service = LookupDefinitionService(snapshot, root)
    }

    private class Block(val text: String, val marks: Int)

    // --- one file ---

    private fun blockOf(sample: String, relative: String, problems: MutableList<String>): Block {
        val path = root.resolve(relative)
        val virtualFile = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path) ?: error("$path was not found in the VFS")
        val file: PsiFile = runReadActionBlocking { PsiManager.getInstance(project).findFile(virtualFile) } ?: error("no PSI for $relative")
        val source = Files.readString(path)
        val roles = service.forPath(path)
        // The daemon asks the Kotlin provider about Kotlin PSI only, and the all-language one leaves Kotlin to it: the same split here.
        val infos = collectedInfos(file, if (file is KtFile) provider else fileProvider).sortedBy { it.startOffset }
        val text = buildString {
            appendLine("== $relative")
            appendLine("roles: " + goldenChecks.describeRoles(roles?.matches?.map { it.role.qualifiedName }.orEmpty(), roles?.outcome))
            for (match in roles?.matches.orEmpty()) {
                val site = match.role.declaredAt
                if (site == null) {
                    problems += "$relative: ${match.role.qualifiedName} has no declaredAt"
                    continue
                }
                appendLine("    ${match.role.qualifiedName} declared at ${site.fileName}:${site.line} | ${goldenChecks.roleLine(site, problems, relative, match.role.qualifiedName)}")
            }
            for (info in infos) {
                val line = source.substring(0, info.startOffset).count { it == '\n' } + 1
                val tooltip = info.lineMarkerTooltip.orEmpty()
                appendLine("$line | ◆ | ${tooltip.replace("\n", " ⏎ ")}")
                for (site in SITE.findAll(tooltip).map { DeclarationSiteRef(it.groupValues[1], it.groupValues[2].toInt()) }) {
                    appendLine("    allowed at ${site.fileName}:${site.line} | ${goldenChecks.ruleLine(site, problems, "$relative:$line")}")
                }
                val menu = info.navigationHandler as? GutterMenu
                if (menu == null) problems += "$relative:$line: the ◆ has no menu"
                val rows = menu?.shown().orEmpty()
                goldenChecks.checkSiblings(relative, rows, problems)
                rows.forEach { row ->
                    appendLine("    menu | $row")
                    if ((row.startsWith("(disabled)") && INFORMATION_ROWS.none { row.startsWith(it) }) || "not found" in row) problems += "$relative:$line: a menu row cannot be chosen: $row"
                }
            }
            if (infos.isEmpty()) appendLine("(no ◆)")
        }
        goldenChecks.checkDeclarationsBound(relative, source, service.fileDeclarationsOf(virtualFile), infos.map { info -> source.substring(0, info.startOffset).count { it == '\n' } + 1 }, problems)
        return Block(text, infos.size)
    }

    // --- the annotations ---

    /** Only sample/jvm has the SARIF of a real run; the other two samples say so. */
    private fun annotationSection(sample: String, violationsSarif: String?, cleanSarif: String?, files: List<String>, problems: MutableList<String>): String {
        if (violationsSarif == null || cleanSarif == null) return "## annotations\n(no SARIF of a real run was taken for sample/$sample: only sample/jvm's)\n"
        val module = service.definitions.single().module.id
        val sarifFile = root.resolve("architecture-test/build/reports/katachi/katachi.sarif")
        fun results(name: String): List<ViolationModel> =
            parseSarifJson(DefinitionFixtures.sarifText(name).replace("file:///__ROOT__/", "file://$root/"), sarifFile, module)

        val found = results(violationsSarif)
        val cited = found.mapNotNull { it.location?.path }.distinct().map { root.relativize(it).toString() }.sorted()
        problems += cited.filter { it !in files }.map { "the SARIF names $it, which is not among the copied sources" }
        val watched = (cited + "src/main/kotlin/com/example/service/HealthService.kt").distinct().sorted()
        return buildString {
            appendLine("## annotations after the check that found nothing (contract/json/$cleanSarif.json)")
            val clean = results(cleanSarif)
            watched.forEach { appendLine(annotationsOf(it, clean)) }
            appendLine()
            appendLine("## annotations after the check that found violations (contract/json/$violationsSarif.json: ${found.size} results)")
            watched.forEach { appendLine(annotationsOf(it, found)) }
        }
    }

    private var checks = 0L

    /** Opens [relative] in an editor after the check with [results] and lists what the daemon underlines. */
    private fun annotationsOf(relative: String, results: List<ViolationModel>): String {
        violations.emit(ViolationsState.Ready(results, DEFINITION_INSTANT.plusSeconds(++checks), false, listOf(LIGHT_SARIF)))
        open(relative, Files.readString(root.resolve(relative)))
        val drawn = annotated()
        return buildString {
            append("== $relative")
            if (drawn.isEmpty()) append("\n(none)")
            drawn.forEach { append("\n").append(goldenChecks.describe(it)) }
        }
    }

    private companion object {
        /** The rows that are shown disabled on purpose: nothing to list, and the count of the siblings the list cut. */
        val INFORMATION_ROWS = listOf("(disabled) — No other file yet", "(disabled) … and ")

        /** `(ServiceRole.kt:76)` in a tooltip: where the line that allowed the declaration was written. */
        val SITE = Regex("""\(([\w.\-]+\.kt):(\d+)\)""")
    }
}
