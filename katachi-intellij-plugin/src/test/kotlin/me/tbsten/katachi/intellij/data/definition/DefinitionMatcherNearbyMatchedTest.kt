package me.tbsten.katachi.intellij.data.definition

import me.tbsten.katachi.intellij.testing.definitionModel
import org.junit.Assert.assertEquals
import org.junit.Test

/** A matched file has no nearby suggestions. */
class DefinitionMatcherNearbyMatchedTest : DefinitionMatcherNearbyTestBase() {
    @Test
    fun `Matched のときは nearby が空`() {
        assertEquals(emptyList<Any>(), DefinitionMatcher(definitionModel(domainUseCase)).matchFile("core/domain/src/main/kotlin/com/example/sample/useCase/GetUserUseCase.kt").nearby)
    }
}
