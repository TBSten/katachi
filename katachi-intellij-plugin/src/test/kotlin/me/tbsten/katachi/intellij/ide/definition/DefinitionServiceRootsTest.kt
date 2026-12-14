package me.tbsten.katachi.intellij.ide.definition

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.testFramework.DumbModeTestUtils
import com.intellij.testFramework.TestActionEvent
import com.intellij.testFramework.replaceService
import me.tbsten.katachi.intellij.ide.KatachiSettings
import me.tbsten.katachi.intellij.ide.RefreshDefinitionAction
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DeclarationVerdict
import me.tbsten.katachi.intellij.model.DefinitionState
import me.tbsten.katachi.intellij.model.Freshness

/** DefinitionService's source roots, dumb mode, and projects with and without a definition module. */
internal class DefinitionServiceRootsTest : DefinitionServiceTestSupport() {
    fun `test 定義の test ソースセット以外のルートは宣言元の候補にも自動再読み込みの契機にも入れない`() {
        KatachiSettings.getInstance(project).autoReloadOnSave = true
        install(autoReloadDelayMillis = 200)
        loaded()
        val arch = definition.definitions.single().module
        addTestSourceRoot(root.resolve("arch/src/integrationTest/kotlin"))
        addTestSourceRoot(root.resolve("arch/src/jvmTest/kotlin"))
        writeFile("arch/src/integrationTest/kotlin/ServiceRole.kt", "// integration\n")
        writeFile("arch/src/jvmTest/kotlin/ServiceRole.kt", "// role\n")

        // Not "two files named ServiceRole.kt": the integration test's one is not the definition's.
        val found = definition.resolve(arch.id, DeclarationSiteRef("ServiceRole.kt", 1)) as ResolvedSite.Found
        assertEquals("jvmTest", found.file.parent.parent.name)

        // The jvmTest save reloads; one in integrationTest does not.
        val until = System.currentTimeMillis() + 1_200
        com.intellij.testFramework.PlatformTestUtil.waitWithEventsDispatching({ "idle" }, { System.currentTimeMillis() >= until }, 10)
        assertEquals(2, gradle.loadRequests.size)
        writeFile("arch/src/integrationTest/kotlin/ServiceRole.kt", "// integration v2\n")
        val until2 = System.currentTimeMillis() + 1_000
        com.intellij.testFramework.PlatformTestUtil.waitWithEventsDispatching({ "idle" }, { System.currentTimeMillis() >= until2 }, 10)
        assertEquals(2, gradle.loadRequests.size)
    }

    fun `test IDE がテストソースルートを知らなければ src_test_kotlin で解決する`() {
        install()
        loaded()
        writeFile("arch/src/test/kotlin/ServiceRole.kt", "// role\n")
        val arch = definition.definitions.single().module
        com.intellij.testFramework.PlatformTestUtil.waitWithEventsDispatching(
            { "unresolved" },
            { definition.resolve(arch.id, DeclarationSiteRef("ServiceRole.kt", 3)) is ResolvedSite.Found },
            10,
        )
    }

    fun `test fileDeclarationsOf は説明のあるファイルに役割ごとの説明を返し古くなっても前の答えを返す`() {
        install()
        loaded()
        val health = writeFile("src/service/HealthService.kt", "class HealthService\n")
        val explained = definition.fileDeclarationsOf(health)
        assertEquals(listOf("Service"), explained.map { it.role.qualifiedName })
        assertEquals(DeclarationVerdict.Allowed, explained.single().declarations.declarations.single().verdict)
        assertEquals(emptyList<Any>(), definition.fileDeclarationsOf(writeFile("src/service/README.md", "")))

        // A save of the definition: the answer stays, marked stale.
        KatachiSettings.getInstance(project).autoReloadOnSave = false
        writeFile("arch/src/test/kotlin/ServiceRole.kt", "// v2\n")
        waitState("stale") { (it as? DefinitionState.Ready)?.freshness is Freshness.Stale }
        val stale = definition.fileDeclarationsOf(health)
        assertEquals(explained.map { it.declarations }, stale.map { it.declarations })
        assertTrue(stale.single().freshness is Freshness.Stale)
        assertTrue(definition.forFile(health)?.freshness is Freshness.Stale)
    }

    fun `test dumb mode でも forFile と resolve が答える`() {
        install()
        loaded()
        val file = writeFile("src/service/HealthService.kt", "class HealthService\n")
        writeFile("arch/src/test/kotlin/ServiceRole.kt", "// role\n")
        val arch = definition.definitions.single().module
        DumbModeTestUtils.runInDumbModeSynchronously(project) {
            assertEquals(listOf("Service"), definition.forFile(file)?.matches?.map { it.role.qualifiedName })
            assertTrue(definition.resolve(arch.id, DeclarationSiteRef("ServiceRole.kt", 1)) is ResolvedSite.Found)
        }
    }

    fun `test 定義モジュールの無いプロジェクトでは DefinitionPorts はサービスを作らない`() {
        val created = mutableListOf<String>()
        val ports = DefinitionPorts(
            serviceExists = { false },
            hasDefinitionModule = { false },
            createDefinition = { created += "definition"; throw AssertionError() },
            createViolations = { created += "violations"; throw AssertionError() },
        )
        assertNull(ports.service())
        assertNull(ports.violations())
        assertEquals(emptyList<String>(), created)
    }

    fun `test 定義モジュールのあるプロジェクトでは DefinitionPorts が両方のサービスを実際に返す`() {
        install()
        val ports = DefinitionPorts(
            serviceExists = { true },
            hasDefinitionModule = { true },
            createDefinition = { definition },
            createViolations = { me.tbsten.katachi.intellij.ide.sarif.FakeViolationsService() },
        )
        assertSame(definition, ports.service())
        assertNotNull(ports.violations())
    }

    fun `test katachi_RefreshDefinition は何も読んでいない状態から実行しても読み込みを始める`() {
        install()
        project.replaceService(KatachiDefinitionService::class.java, definition, testRootDisposable)
        assertEquals(DefinitionState.NotLoaded, definition.state.value)

        val action = ActionManager.getInstance().getAction(RefreshDefinitionAction.ID)
        action.actionPerformed(TestActionEvent.createTestEvent(action, SimpleDataContext.getProjectContext(project)))

        waitState("loaded") { it is DefinitionState.Ready && !projectService.viewModel.isLoadRunning }
        assertEquals(1, gradle.loadRequests.size)
    }
}
