package me.tbsten.katachi.intellij.uitest.pbt.authoring

import io.kotest.property.checkAll
import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.presentation.authoring.argCandidates
import me.tbsten.katachi.intellij.presentation.authoring.bindTemplate
import me.tbsten.katachi.intellij.presentation.authoring.captureCandidates
import me.tbsten.katachi.intellij.presentation.authoring.templateSpecCandidates
import me.tbsten.katachi.intellij.testing.branch
import me.tbsten.katachi.intellij.testing.capture
import me.tbsten.katachi.intellij.testing.englishAuthoring
import me.tbsten.katachi.intellij.testing.template
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * What the strings of a definition offer (ide-authoring design 3.1), over generated definitions: templates with
 * parameters, branch-added parameters and captures; roles whose layout entries carry `.template { }` sites in a
 * few files and lines; and a generated answer to "does this site resolve to the open file".
 *
 * - the template a `captureValue` stands for is on the open file, the line of the call when some site has it, else the
 *   nearest, the first declared on a tie; no site there, no template
 * - its candidates are that template's captures, each once
 * - `arg` offers the parameters of every branch and the captures, each name once; an unknown template offers nothing
 * - the specifiers offered are those of the templates, each once, and no alias repeats the specifier
 * - a template set's row is never offered as a member and has no `arg` candidates, though it sits among the templates
 * - `arg` reads a short specifier (the role's plain name, with `.id` for a template that has one) as the complete one
 */
class CompletionCandidatesPropertyTest : CompletionCandidatesPropertyTestBase() {
    // covers: 補完 (a)
    @Test
    fun `captureValue が指すテンプレートは 同じ行を持つものがあればそれ 無ければ最も近いもの 同じ近さなら先に宣言されたもの`() = runBlocking<Unit> {
        checkAll(config, scenarioArb) { scenario ->
            val binding = bindTemplate(scenario.fileName, scenario.line, scenario.snapshots, scenario.resolves)
            val expected = scenario.sitesHere().minByOrNull { abs(it.line - scenario.line) }
            if (expected == null) {
                assertNull("$scenario", binding)
            } else {
                assertNotNull("$scenario", binding)
                assertEquals("$scenario", expected.spec, binding!!.template.template)
                assertEquals("$scenario", expected.snapshot, binding.snapshot)
            }
        }
    }

    // covers: 補完 (b)
    @Test
    fun `captureValue の候補は結んだテンプレートの capture を1つずつ`() = runBlocking<Unit> {
        checkAll(config, scenarioArb) { scenario ->
            val binding = bindTemplate(scenario.fileName, scenario.line, scenario.snapshots, scenario.resolves) ?: return@checkAll
            val names = captureCandidates(binding, englishAuthoring).map { it.text }
            assertEquals("$scenario", binding.template.detail!!.captures.map { it.name }.distinct(), names)
            assertTrue("$scenario", captureCandidates(binding, englishAuthoring).all { it.tailText == " (${binding.template.template})" })
        }
    }

    // covers: 補完 (c)
    @Test
    fun `arg の候補は どの分岐のパラメータも capture も 名前ごとに1つ 知らないテンプレートには無い`() = runBlocking<Unit> {
        checkAll(config, scenarioArb) { scenario ->
            for (template in scenario.allTemplates) {
                val detail = template.detail!!
                val expected = (detail.captures.map { it.name } + detail.parameters.map { it.name } + detail.branches.flatMap { b -> b.addedParameters.map { it.name } })
                    .toSet()
                val names = argCandidates(template.template, scenario.snapshots, englishAuthoring).map { it.text }
                assertEquals("$scenario ${template.template}", expected, names.toSet())
                assertEquals("$scenario ${template.template}", names.size, names.distinct().size)
            }
            assertEquals("$scenario", emptyList<String>(), argCandidates("no.such.template", scenario.snapshots, englishAuthoring).map { it.text })
        }
    }

    // covers: 補完 (d)
    @Test
    fun `template の候補は全テンプレートの指定を1つずつ 別名は指定そのものを繰り返さない`() = runBlocking<Unit> {
        checkAll(config, scenarioArb) { scenario ->
            val candidates = templateSpecCandidates(scenario.snapshots)
            assertEquals("$scenario", scenario.allTemplates.map { it.template }.distinct(), candidates.map { it.text })
            assertTrue("$scenario", candidates.all { it.text !in it.aliases })
            // The role's own name and the id always find the template.
            for (template in scenario.allTemplates) {
                val candidate = candidates.first { it.text == template.template }
                assertTrue("$scenario ${template.template}", template.roleName.substringAfterLast('.') in candidate.aliases + candidate.text.split('.'))
            }
        }
    }

    // covers: 補完 (e)
    @Test
    fun `組の行は template の候補にも arg の候補にも出ない`() = runBlocking<Unit> {
        checkAll(config, scenarioArb) { scenario ->
            val offered = templateSpecCandidates(scenario.snapshots).map { it.text }
            for (set in scenario.setRows) {
                assertTrue("$scenario ${set.template}", set.template !in offered)
                assertEquals("$scenario ${set.template}", emptyList<String>(), argCandidates(set.template, scenario.snapshots, englishAuthoring).map { it.text })
            }
        }
    }

    // covers: 補完 (f)
    @Test
    fun `arg の候補は 短い指定でも完全な指定と同じ`() = runBlocking<Unit> {
        checkAll(config, scenarioArb) { scenario ->
            for (template in scenario.allTemplates) {
                val full = argCandidates(template.template, scenario.snapshots, englishAuthoring).map { it.text }
                val plainRole = template.roleName.substringAfterLast('.')
                val short = listOfNotNull(plainRole, template.summary.id?.let { "$plainRole.$it" })
                for (spec in short) {
                    assertEquals("$scenario $spec", full, argCandidates(spec, scenario.snapshots, englishAuthoring).map { it.text })
                }
            }
        }
    }
}
