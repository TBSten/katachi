package me.tbsten.katachi.test.architecture.spec

import com.lemonappdev.konsist.api.declaration.KoBaseDeclaration
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.provider.KoLocationProvider
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.test.architecture.konsist.KDOC_EXAMPLE_RULE
import me.tbsten.katachi.test.architecture.konsist.KDOC_TAG_ORDER_RULE
import me.tbsten.katachi.test.architecture.konsist.keepsBlockTagsLast
import me.tbsten.katachi.test.architecture.konsist.PUBLISHED_MODULES
import me.tbsten.katachi.test.architecture.konsist.mainFilesOf
import me.tbsten.katachi.test.architecture.konsist.publicDeclarationsOf
import me.tbsten.katachi.test.architecture.konsist.showsExample

/**
 * What every published module asks of its public declarations: a KDoc with an example and the block
 * tags last. It reads each module's main source
 * as a whole, so a role does not repeat it.
 */
class PublicDeclarationSpec : FreeSpec({
    "読む対象のファイルが 1 つ以上ある" {
        PUBLISHED_MODULES.forEach { module -> withClue(module) { filesOf(module).isNotEmpty() shouldBe true } }
    }

    "public 宣言に KDoc があり、型とトップレベル関数の KDoc は例を含む" {
        withClue(KDOC_EXAMPLE_RULE) {
            publishedFiles().flatMap { file -> publicDeclarationsOf(file).filterNot(::showsExample).map { it.describe() } } shouldBe emptyList()
        }
    }

    "ブロックタグ（@param 等）より後ろに見出しや本文を置かない" {
        withClue(KDOC_TAG_ORDER_RULE) {
            publishedFiles().flatMap { file -> publicDeclarationsOf(file).filterNot(::keepsBlockTagsLast).map { it.describe() } } shouldBe emptyList()
        }
    }
})

private fun publishedFiles(): List<KoFileDeclaration> = PUBLISHED_MODULES.flatMap(::mainFilesOf)

private fun filesOf(module: String): List<KoFileDeclaration> = mainFilesOf(module)

private fun KoBaseDeclaration.describe(): String = (this as? KoLocationProvider)?.location ?: toString()

private inline fun <R> withClue(clue: String, block: () -> R): R = io.kotest.assertions.withClue(clue, block)
