package me.tbsten.katachi.intellij.data

import me.tbsten.katachi.intellij.data.definition.DefinitionMatcher
import me.tbsten.katachi.intellij.model.LayoutEntryKind
import me.tbsten.katachi.intellij.model.MatchOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Files real katachi matched get the same Role from the plugin's matcher. */
class RealDefinitionMatchedFilesContractTest : RealDefinitionContractTestBase() {
    @Test
    fun `実 katachi が書いた layout で git の追跡ファイルは baseline が抑えたものを除きすべて照合が役割か ignore に振り分ける`() {
        for (sample in samples) {
            val tracked = gitTrackedFilesOf(sample.liveDirectory)
            assumeTrue("git ls-files is not available in ${sample.liveDirectory}", tracked != null)
            val matcher = DefinitionMatcher(sample.definition)
            val unexpected = tracked!!.mapNotNull { file ->
                val match = matcher.matchFile(file)
                if (match.outcome == MatchOutcome.Matched || match.outcome is MatchOutcome.Ignored) null else file
            }
            assertEquals("${sample.name}: tracked files the plugin's matcher does not accept, against the ones the baseline holds back", sample.heldBack, unexpected)
            assertEquals("${sample.name}: every glob compiles", emptyList<Any>(), matcher.skippedGlobs)
        }
    }

    @Test
    fun `matchedFiles の全件が照合でも同じ役割に当たる`() {
        for (sample in samples) {
            val definition = sample.definition
            val matcher = DefinitionMatcher(definition)
            for (role in definition.roles) {
                for (entry in role.layout.filter { it.kind == LayoutEntryKind.File || it.kind == LayoutEntryKind.AnyFile }) {
                    for (file in entry.matchedFiles) {
                        val roles = matcher.matchFile(file).matches.map { it.role.qualifiedName }
                        assertTrue("${sample.name}: $file (${role.qualifiedName}[${entry.index}]) matched $roles", role.qualifiedName in roles)
                    }
                }
            }
        }
    }
}
