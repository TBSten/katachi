package me.tbsten.katachi.test.architecture.spec

import com.lemonappdev.konsist.api.declaration.KoBaseDeclaration
import com.lemonappdev.konsist.api.provider.KoLocationProvider
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.test.architecture.konsist.IMPL_VISIBILITY_RULE
import me.tbsten.katachi.test.architecture.konsist.PUBLISHED_MODULES
import me.tbsten.katachi.test.architecture.konsist.exposedImplsOf
import me.tbsten.katachi.test.architecture.konsist.mainFilesOf

/**
 * `Impl` is the name of an implementation kept away from users. Every published module's main source
 * is read, so a role does not repeat it.
 */
class ImplSpec : FreeSpec({
    "名前が Impl でおわるものは public ではない、または @InternalKatachiApi が付与されている" {
        withClue(IMPL_VISIBILITY_RULE) {
            PUBLISHED_MODULES.flatMap(::mainFilesOf).flatMap(::exposedImplsOf).map { it.describe() } shouldBe emptyList()
        }
    }
})

private fun KoBaseDeclaration.describe(): String = (this as? KoLocationProvider)?.location ?: toString()
