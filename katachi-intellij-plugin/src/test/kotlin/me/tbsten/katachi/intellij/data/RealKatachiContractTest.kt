package me.tbsten.katachi.intellij.data

import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.data.generate.TemplateArgsEntry
import me.tbsten.katachi.intellij.data.generate.TemplateRunStatus
import me.tbsten.katachi.intellij.data.generate.parseTemplateOutput
import me.tbsten.katachi.intellij.data.generate.templateArgsOf
import me.tbsten.katachi.intellij.data.gradle.GradleRunListener
import me.tbsten.katachi.intellij.data.load.LoadResult
import me.tbsten.katachi.intellij.data.load.DefinitionLoader
import me.tbsten.katachi.intellij.presentation.ExpectedLocation
import me.tbsten.katachi.intellij.presentation.OnExistingChoice
import me.tbsten.katachi.intellij.presentation.expectedFilesOf
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.FakeFileSystem
import me.tbsten.katachi.intellij.testing.FakeGradleTaskRunner
import me.tbsten.katachi.intellij.testing.FakeRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Path

/**
 * Pins the plugin to what katachi really prints and writes. The fixtures `json/sample-*.json` and
 * `output/real-jvm-*.log` are unedited outputs of the samples (only the project root is replaced by
 * `file:///__ROOT__`), so a change of shape on katachi's side makes this test fail once the
 * fixtures are refreshed from the samples.
 *
 * `json/sample-android-with-captures.json` and `json/sample-kmp-with-captures.json` are the outputs from before `.module { }` was removed from the samples; they are kept so that `modulePlacements` stays covered.
 */
class RealKatachiContractTest : RealKatachiContractTestBase() {
    // ---- JSON of the three samples ----

    @Test
    fun `sample-jvmのJSONから予想したパスが実際に書かれたパスと一致する`() {
        val service = detailOf("sample-jvm", "domain.Service")
        val expected = expectedFilesOf(service, mapOf("name" to "IdePluginProbe")).single()
        val location = expected.location as? ExpectedLocation.Known ?: throw AssertionError("${expected.location}")

        assertEquals(parseTemplateOutput(realOutput("success")).written, listOf(root.resolve(location.path)))
    }

    @Test
    fun `sample-jvmのJSONから組んだ引数は実際に通した引数と同じになる`() {
        val service = detailOf("sample-jvm", "domain.Service")
        val args = templateArgsOf("domain.Service", service, mapOf("name" to "IdePluginProbe", "kdoc" to ""), OnExistingChoice.Fail)
        assertEquals(listOf("template" to "domain.Service", "onExisting" to "fail", "name" to "IdePluginProbe"), args)
    }

    @Test
    fun `sample-androidのJSONは他のパラメータを読む既定値をそのまま持ち空なら送らない`() {
        val component = detailOf("sample-android", "ui.Component")
        // "name" is now a capture (the file name is `${name}.kt` directly, no more "App" prefix
        // katachi added inside the template), so it is no longer among `parameters`.
        assertEquals(listOf("previewText"), component.parameters.map { it.name })
        assertEquals("\${name}", component.parameters[0].default)
        assertEquals(listOf("name"), component.captures.map { it.name })
        assertTrue(component.captures.single().isRequired)
        val files = expectedFilesOf(component, mapOf("name" to "Button"))
        assertEquals(ExpectedLocation.Known("ui/src/main/kotlin/com/example/sample/ui/component/Button.kt"), files.single().location)
        val args = templateArgsOf("ui.Component", component, mapOf("name" to "Button"), OnExistingChoice.Fail)
        assertEquals(listOf("template", "onExisting", "name"), args.map { it.first })
    }

    @Test
    fun `sample-kmpのJSONはrepositoryとrepositoryImplの2つのテンプレートに分かれそれぞれ1ファイルを生成する`() {
        // The old single "data/Repository" role with a `withImpl` branch (2 files collapsing to 1)
        // is gone: the pair is now two templates of one role, each writing its own one file, chosen
        // together by `--arg template=data.Repository.repository,data.Repository.repositoryImpl`
        // (design draft section 6, "IDE の複数選択").
        val repository = detailByTemplate("sample-kmp-with-captures", "data.Repository.repository")
        val repositoryImpl = detailByTemplate("sample-kmp-with-captures", "data.Repository.repositoryImpl")
        assertEquals(listOf("item"), repository.parameters.map { it.name })
        assertEquals(listOf("name"), repository.captures.map { it.name })

        assertEquals(
            ExpectedLocation.Known("data/src/commonMain/kotlin/com/example/kmp/data/user/UserRepository.kt"),
            expectedFilesOf(repository, mapOf("name" to "User")).single().location,
        )
        assertEquals(
            ExpectedLocation.Known("data/src/commonMain/kotlin/com/example/kmp/data/user/UserRepositoryImpl.kt"),
            expectedFilesOf(repositoryImpl, mapOf("name" to "User")).single().location,
        )

        val entries = listOf(
            TemplateArgsEntry("data.Repository.repository", repository, mapOf("name" to "User")),
            TemplateArgsEntry("data.Repository.repositoryImpl", repositoryImpl, mapOf("name" to "User")),
        )
        assertEquals("template" to "data.Repository.repository,data.Repository.repositoryImpl", templateArgsOf(entries, OnExistingChoice.Fail).first())
    }

    @Test
    fun `sample-kmpで既定値のままのパラメータは送らず変えたら送る`() {
        val repository = detailOf("sample-kmp", "data.Repository")
        val untouched = templateArgsOf("data.Repository.repository", repository, mapOf("name" to "User"), OnExistingChoice.Fail)
        assertEquals(listOf("template", "onExisting", "name"), untouched.map { it.first })
        val changed = templateArgsOf("data.Repository.repository", repository, mapOf("name" to "User", "item" to "Int"), OnExistingChoice.Fail)
        assertEquals("item" to "Int", changed.last())
    }

    @Test
    fun `sample-jvmのcaptureを持つ役割はJSONの生成コマンドと同じ--argを組み値の入った生成先を予想する`() {
        val controller = detailOf("sample-jvm-with-captures", "api.Controller")
        val inputs = mapOf("resource" to "user", "name" to "User")

        val args = templateArgsOf("api.Controller", controller, inputs, OnExistingChoice.Fail)
        val exampleArgNames = Regex("""--arg (\w+)=""").findAll(controller.exampleCommand).map { it.groupValues[1] }.toList()
        assertEquals(exampleArgNames, (args - ("onExisting" to "fail")).map { it.first })
        assertEquals(
            ExpectedLocation.Known("src/main/kotlin/com/example/controller/user/UserController.kt"),
            expectedFilesOf(controller, inputs).single().location,
        )
    }

    // ---- katachiInternalTemplatesJson ----

    @Test
    fun `JSONのタスクがキャッシュから戻り何も出力しなくてもファイルから読む`() = runBlocking {
        val fs = FakeFileSystem()
        val lines = realOutput("internalTemplatesJson")
        assertTrue(lines.any { it.endsWith(":katachiInternalTemplatesJson FROM-CACHE") })
        val runner = FakeGradleTaskRunner(fs) { _, _ ->
            FakeRun(lines, writes = mapOf(definition.templateDescriptionJson to ContractFixtures.json("sample-jvm")))
        }
        val result = DefinitionLoader(runner, fs).load(listOf(definition), emptyMap(), object : GradleRunListener {})

        val loaded = result as? LoadResult.Loaded ?: throw AssertionError("$result")
        assertEquals(listOf("domain.Service"), loaded.snapshots.single().templates.map { it.template })
        assertEquals(listOf(":architecture-test:katachiInternalTemplatesJson"), runner.requests.single().taskNames)
    }

    // ---- katachiTemplate outputs ----

    @Test
    fun `実際の成功出力から書いたファイルとルートを読む`() {
        val output = parseTemplateOutput(realOutput("success"))
        assertEquals(root, output.projectRoot)
        assertEquals(listOf(probeService), output.written)
        assertTrue(output.reachedKatachi)
        assertEquals(TemplateRunStatus.Ok, output.status)
    }

    @Test
    fun `実際のskip出力から書かなかった既存ファイルを読む`() {
        val output = parseTemplateOutput(realOutput("skip"))
        assertEquals(listOf(probeService), output.skippedExisting)
        assertEquals(emptyList<Path>(), output.written)
        assertEquals(TemplateRunStatus.Ok, output.status)
    }

    @Test
    fun `実際のoverwrite出力から上書きしたファイルを読む`() {
        val output = parseTemplateOutput(realOutput("overwrite"))
        assertEquals(listOf(probeService), output.overwritten)
        assertEquals(listOf(probeService), output.written)
    }
}
