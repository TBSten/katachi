package me.tbsten.katachi.test.architecture.spec

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoBaseDeclaration
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.provider.KoLocationProvider
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.test.architecture.konsist.INTERNAL_PACKAGE_RULE
import me.tbsten.katachi.test.architecture.konsist.KDOC_EXAMPLE_RULE
import me.tbsten.katachi.test.architecture.konsist.KDOC_TAG_ORDER_RULE
import me.tbsten.katachi.test.architecture.konsist.keepsBlockTagsLast
import me.tbsten.katachi.test.architecture.konsist.misplacedDeclarationsOf
import me.tbsten.katachi.test.architecture.konsist.publicDeclarationsOf
import me.tbsten.katachi.test.architecture.konsist.showsExample

/**
 * What every published module asks of its public declarations: a KDoc with an example, the block
 * tags last, and `internal` ones only in an `.internal` package. It reads each module's main source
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

    "internal の宣言は .internal パッケージに、それ以外はその外に置く" {
        withClue(INTERNAL_PACKAGE_RULE) {
            PUBLISHED_MODULES.flatMap { module ->
                val files = filesOf(module)
                val sealedParents = files
                    .flatMap { it.classes(includeNested = true) + it.interfaces(includeNested = true) }
                    .filter { it.hasSealedModifier }
                    .map { it.name }
                    .toSet()
                files.flatMap { misplacedDeclarationsOf(it, sealedParents) }.map { it.describe() }
            } shouldBe emptyList()
        }
    }
})

private val PUBLISHED_MODULES: List<String> = listOf(
    "katachi",
    "katachi-konsist",
    "katachi-konture",
    "katachi-script",
)

private fun publishedFiles(): List<KoFileDeclaration> = PUBLISHED_MODULES.flatMap(::filesOf)

private fun filesOf(module: String): List<KoFileDeclaration> =
    Konsist.scopeFromDirectory("$module/src/main/kotlin").files

private fun KoBaseDeclaration.describe(): String = (this as? KoLocationProvider)?.location ?: toString()

private inline fun <R> withClue(clue: String, block: () -> R): R = io.kotest.assertions.withClue(clue, block)
