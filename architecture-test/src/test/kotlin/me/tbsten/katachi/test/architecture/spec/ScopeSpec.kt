package me.tbsten.katachi.test.architecture.spec

import com.lemonappdev.konsist.api.declaration.KoBaseDeclaration
import com.lemonappdev.konsist.api.provider.KoLocationProvider
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.test.architecture.konsist.PUBLISHED_MODULES
import me.tbsten.katachi.test.architecture.konsist.SCOPE_INTERFACE_RULE
import me.tbsten.katachi.test.architecture.konsist.mainFilesOf
import me.tbsten.katachi.test.architecture.konsist.nonInterfaceScopesOf

/**
 * `Scope` is the receiver of a DSL block. Every published module's main source is read, so a role
 * does not repeat it.
 */
class ScopeSpec : FreeSpec({
    "名前が Scope でおわるものは interface" {
        withClue(SCOPE_INTERFACE_RULE) {
            PUBLISHED_MODULES.flatMap(::mainFilesOf).flatMap(::nonInterfaceScopesOf).map { it.describe() } shouldBe emptyList()
        }
    }
})

private fun KoBaseDeclaration.describe(): String = (this as? KoLocationProvider)?.location ?: toString()
