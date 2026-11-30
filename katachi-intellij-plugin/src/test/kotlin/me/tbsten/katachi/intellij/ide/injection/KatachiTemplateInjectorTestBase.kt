package me.tbsten.katachi.intellij.ide.injection

import com.intellij.lang.injection.InjectedLanguageManager
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import me.tbsten.katachi.intellij.AnalysisTestBase
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

internal abstract class KatachiTemplateInjectorTestBase : AnalysisTestBase() {
    /** The definition file itself; `myFixture.file` is the fragment instead while the caret is in one. */
    internal lateinit var hostFile: PsiFile

    internal fun configure(source: String) {
        val configured = myFixture.configureByText("Architecture.kt", "fun definitions() {\n${source.trimIndent()}\n}\n")
        hostFile = InjectedLanguageManager.getInstance(project).getTopLevelFile(configured)
    }

    /** The errors highlighted inside [host]: the definition itself does not resolve here, only the template's content counts. */
    internal fun errorsIn(host: KtStringTemplateExpression): List<String> =
        myFixture.doHighlighting(HighlightSeverity.ERROR)
            .filter { host.textRange.contains(it.startOffset) }
            .map { "${it.description} at ${it.startOffset}" }

    /** The one string whose text contains [marker], so that nested strings (`capture("x")`) do not count. */
    internal fun hostContaining(marker: String): KtStringTemplateExpression {
        val hosts = PsiTreeUtil.findChildrenOfType(hostFile, KtStringTemplateExpression::class.java)
            .filter { it.text.contains(marker) }
        // The innermost one when strings are nested.
        return hosts.single { host -> hosts.none { it !== host && PsiTreeUtil.isAncestor(host, it, true) } }
    }

    internal fun injectedInto(marker: String): PsiFile? {
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        return injectedFileOf(hostContaining(marker))
    }

    internal fun injectedIntoExactly(text: String): PsiFile? =
        injectedFileOf(PsiTreeUtil.findChildrenOfType(hostFile, KtStringTemplateExpression::class.java).single { it.text == text })

    internal fun injectedFileOf(host: KtStringTemplateExpression): PsiFile? = runReadActionBlocking {
        val files = InjectedLanguageManager.getInstance(project).getInjectedPsiFiles(host).orEmpty()
            .map { it.first.containingFile }.distinct()
        assertTrue("at most one injection per string: $files", files.size <= 1)
        files.singleOrNull()
    }
}
