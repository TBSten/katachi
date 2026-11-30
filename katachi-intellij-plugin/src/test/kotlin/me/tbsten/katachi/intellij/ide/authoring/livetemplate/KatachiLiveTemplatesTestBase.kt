package me.tbsten.katachi.intellij.ide.authoring.livetemplate

import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.module.Module
import com.intellij.openapi.projectRoots.JavaSdk
import com.intellij.openapi.projectRoots.Sdk
import com.intellij.openapi.roots.ContentEntry
import com.intellij.openapi.roots.ModifiableRootModel
import com.intellij.testFramework.LightProjectDescriptor
import com.intellij.testFramework.PsiTestUtil
import com.intellij.testFramework.replaceService
import me.tbsten.katachi.intellij.AnalysisTestBase
import me.tbsten.katachi.intellij.ide.authoring.AuthoringPorts
import me.tbsten.katachi.intellij.ide.definition.FakeDefinitionModelService
import me.tbsten.katachi.intellij.ide.definition.ResolvedSite
import me.tbsten.katachi.intellij.model.CaptureRef
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DefinitionState
import me.tbsten.katachi.intellij.model.Freshness
import me.tbsten.katachi.intellij.testing.DEFINITION_ROOT
import me.tbsten.katachi.intellij.testing.declaredAt
import me.tbsten.katachi.intellij.testing.definitionModel
import me.tbsten.katachi.intellij.testing.definitionSnapshot
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.roleModel
import java.io.File

internal abstract class KatachiLiveTemplatesTestBase : AnalysisTestBase() {
    override fun getProjectDescriptor(): LightProjectDescriptor = WITH_KOTLIN_STDLIB

    override fun setUp() {
        super.setUp()
        KATACHI_STUBS.forEach { (path, text) -> myFixture.addFileToProject(path, text) }
    }

    /** Types [abbreviation] at the top level of [fileName] and presses Tab; outside template testing the template ends at once with its defaults. */
    internal fun expand(fileName: String, abbreviation: String): Expansion {
        myFixture.configureByText(fileName, "package com.example\n\n<caret>\n")
        myFixture.type(abbreviation)
        myFixture.performEditorAction(IdeActions.ACTION_EXPAND_LIVE_TEMPLATE_BY_TAB)
        return Expansion.of(myFixture.editor.document.text)
    }

    internal fun assertNoErrors() {
        val errors = myFixture.doHighlighting(HighlightSeverity.ERROR).map { it.description }
        assertTrue("errors in the expansion: $errors\n${myFixture.editor.document.text}", errors.isEmpty())
    }

    /**
     * Opens `ServiceRole.kt` with the role `domain.Service` declared at its line 3 (where the caret is) over a definition that says
     * the role holds [files] (the path from the project root and the text), and puts the files where the live template can read them.
     */
    internal fun openRoleHolding(pattern: String, captures: List<CaptureRef>, files: Map<String, String>) {
        val service = FakeDefinitionModelService()
        val onDisk = files.mapKeys { (path, _) -> DEFINITION_ROOT.resolve(path) }.mapValues { (path, text) ->
            myFixture.addFileToProject(path.toString().removePrefix("/w/repo/"), text).virtualFile
        }
        project.replaceService(AuthoringPorts::class.java, AuthoringPorts { service }, testRootDisposable)
        project.replaceService(LiveTemplatePorts::class.java, LiveTemplatePorts { onDisk[it] }, testRootDisposable)
        val role = roleModel("domain.Service", layoutEntry(pattern, captures = captures, matchedFiles = files.keys.toList())).declaredAt("ServiceRole.kt", 3)
        service.emit(DefinitionState.Ready(listOf(definitionSnapshot(definitionModel(role))), Freshness.Fresh))
        myFixture.configureByText("ServiceRole.kt", "package com.example\n\n<caret>\n")
        service.resolveWith(DeclarationSiteRef("ServiceRole.kt", 3), ResolvedSite.Found(myFixture.file.virtualFile, 3))
    }

    internal fun expandHere(abbreviation: String): Expansion {
        myFixture.type(abbreviation)
        myFixture.performEditorAction(IdeActions.ACTION_EXPAND_LIVE_TEMPLATE_BY_TAB)
        return Expansion.of(myFixture.editor.document.text)
    }

    /** [text] with every run of spaces made one, for an empty lambda the formatter may write as `{ }` or `{  }`. */
    internal fun squeezed(text: String): String = text.replace(Regex(" +"), " ")

    /** A document split into its imports and the rest, without blank lines: how many the formatter keeps is the IDE's code style, not the template's. */
    internal data class Expansion(val imports: Set<String>, val body: String) {
        companion object {
            fun of(text: String): Expansion {
                val lines = text.lines().map { it.trimEnd() }
                val imports = lines.filter { it.startsWith("import ") }.map { it.removePrefix("import ") }.toSet()
                val body = lines.filterNot { it.isEmpty() || it.startsWith("import ") || it.startsWith("package ") }.joinToString("\n")
                return Expansion(imports, body)
            }
        }
    }

    internal companion object {
        /**
         * The empty light project of BasePlatformTestCase plus what the expanded code needs to resolve: the JDK the test runs on
         * (String has java.io.Serializable as a supertype) and the Kotlin stdlib that the test task names in `katachi.test.kotlinStdlib`.
         */
        val WITH_KOTLIN_STDLIB: LightProjectDescriptor = object : LightProjectDescriptor() {
            // One instance: the platform registers the SDK it gets here for each test and sets the same one on the module.
            private val jdk: Sdk by lazy { JavaSdk.getInstance().createJdk("katachi test JDK", System.getProperty("java.home"), false) }

            override fun getSdk(): Sdk = jdk

            override fun configureModule(module: Module, model: ModifiableRootModel, contentEntry: ContentEntry) {
                super.configureModule(module, model, contentEntry)
                val jar = File(checkNotNull(System.getProperty("katachi.test.kotlinStdlib")) { "katachi.test.kotlinStdlib is not set: run the test from Gradle" })
                PsiTestUtil.addLibrary(model, "kotlin-stdlib", jar.parent, jar.name)
            }
        }

        val KATACHI_STUBS: Map<String, String> = mapOf(
            "katachi/ExperimentalKatachiApi.kt" to """
                package me.tbsten.katachi

                @RequiresOptIn
                annotation class ExperimentalKatachiApi
            """.trimIndent(),
            "katachi/Dsl.kt" to """
                package me.tbsten.katachi.dsl

                interface DeclarationContainerScope {
                    fun String.role(block: RoleScope.() -> Unit)
                    fun String.group(block: GroupScope.() -> Unit)
                    @me.tbsten.katachi.ExperimentalKatachiApi
                    fun String.templateSet(block: TemplateSetScope.() -> Unit)
                }

                class TemplateParameter<T>(private val value: T) {
                    operator fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): T = value
                }

                interface TemplateSetScope {
                    var title: String?
                    var summary: String?
                    fun stringParameter(default: String? = null): TemplateParameter<String>
                    fun template(specifier: String, block: TemplateSetMemberScope.() -> Unit = {})
                }

                interface TemplateSetMemberScope {
                    fun arg(name: String, value: String)
                }

                interface RoleScope {
                    var title: String
                    var summary: String?
                    fun layout(block: () -> Unit)
                }

                interface GroupScope : DeclarationContainerScope {
                    var title: String
                    var summary: String?
                }

                class Architecture

                fun architecture(block: DeclarationContainerScope.() -> Unit): Architecture = Architecture()

                @me.tbsten.katachi.ExperimentalKatachiApi
                interface TemplateScope {
                    fun captureValue(name: String): String
                }
            """.trimIndent(),
            "katachi/Check.kt" to """
                package me.tbsten.katachi.check

                class FileConstraintCheck

                @me.tbsten.katachi.ExperimentalKatachiApi
                fun me.tbsten.katachi.dsl.Architecture.assert(check: FileConstraintCheck) {}
            """.trimIndent(),
            "katachi/Konsist.kt" to """
                package me.tbsten.katachi.konsist

                fun String.konsist(block: Any.() -> Unit) {}
            """.trimIndent(),
            "katachi/Test.kt" to """
                package org.junit.jupiter.api

                annotation class Test
            """.trimIndent(),
            "katachi/KtFileContent.kt" to """
                package me.tbsten.katachi.konsist.declarations

                interface KtFileContentScope {
                    val fileName: String
                    val `class`: Any
                    val `val`: Any
                    val private: Any
                    val anythingElse: Any
                    fun `package`(pattern: String)
                    fun `import`(pattern: String)
                    fun required(vararg line: Any, block: () -> Unit = {})
                    fun allow(vararg line: Any, block: () -> Unit = {})
                }

                // The real one takes a context(FileConstraintScope), which the light project cannot declare without -Xcontext-parameters.
                @me.tbsten.katachi.ExperimentalKatachiApi
                fun ktFileContent(block: KtFileContentScope.() -> Unit) {}
            """.trimIndent(),
        )
    }
}
