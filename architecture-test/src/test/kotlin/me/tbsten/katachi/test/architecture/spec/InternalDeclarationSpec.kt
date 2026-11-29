package me.tbsten.katachi.test.architecture.spec

import com.lemonappdev.konsist.api.declaration.KoBaseDeclaration
import com.lemonappdev.konsist.api.provider.KoLocationProvider
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.test.architecture.konsist.INTERNAL_PACKAGE_RULE
import me.tbsten.katachi.test.architecture.konsist.PUBLISHED_MODULES
import me.tbsten.katachi.test.architecture.konsist.isInInternalPackage
import me.tbsten.katachi.test.architecture.konsist.mainFilesOf
import me.tbsten.katachi.test.architecture.konsist.misplacedDeclarationsOf
import me.tbsten.katachi.test.architecture.konsist.nonPublicInternalApiOf

/**
 * What every published module asks of `internal`: where it sits, and what `@InternalKatachiApi`
 * may be put on. A public declaration that carries `@InternalKatachiApi` counts as internal.
 */
class InternalDeclarationSpec : FreeSpec({
    "internal パッケージ内には public 宣言を置かない（@InternalKatachiApi が付いていれば internal と見なす）" {
        withClue(INTERNAL_PACKAGE_RULE) {
            misplaced().filter { (file, _) -> isInInternalPackage(file) }.map { it.second } shouldBe emptyList()
        }
    }

    "internal の宣言は .internal パッケージの外に置かない" {
        withClue(INTERNAL_PACKAGE_RULE) {
            misplaced().filterNot { (file, _) -> isInInternalPackage(file) }.map { it.second } shouldBe emptyList()
        }
    }

    "InternalKatachiApi は public 宣言のみに設定可能" {
        withClue("@InternalKatachiApi は public な宣言の印。internal / private / protected な宣言には付けない") {
            PUBLISHED_MODULES.flatMap(::mainFilesOf).flatMap(::nonPublicInternalApiOf).map { it.describe() } shouldBe emptyList()
        }
    }
})

private fun misplaced() = PUBLISHED_MODULES.flatMap { module ->
    val files = mainFilesOf(module)
    val sealedParents = files
        .flatMap { it.classes(includeNested = true) + it.interfaces(includeNested = true) }
        .filter { it.hasSealedModifier }
        .map { it.name }
        .toSet()
    files.flatMap { file -> misplacedDeclarationsOf(file, sealedParents).map { file to it.describe() } }
}

private fun KoBaseDeclaration.describe(): String = (this as? KoLocationProvider)?.location ?: toString()
