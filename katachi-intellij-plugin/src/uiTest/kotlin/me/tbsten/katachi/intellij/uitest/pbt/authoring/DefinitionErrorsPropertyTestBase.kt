package me.tbsten.katachi.intellij.uitest.pbt.authoring

import io.kotest.property.Arb
import io.kotest.property.PropTest
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.toPropTestConfig
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DefinitionErrorModel
import me.tbsten.katachi.intellij.model.DefinitionErrorPhase
import me.tbsten.katachi.intellij.model.DefinitionErrors
import me.tbsten.katachi.intellij.model.DefinitionErrorsEvent
import me.tbsten.katachi.intellij.model.DescriptionSnapshot
import me.tbsten.katachi.intellij.model.GradleFailure
import me.tbsten.katachi.intellij.model.LoadFailure
import me.tbsten.katachi.intellij.model.after
import me.tbsten.katachi.intellij.model.KatachiModule
import me.tbsten.katachi.intellij.presentation.DefinitionStateSource
import me.tbsten.katachi.intellij.presentation.KatachiScreenState
import me.tbsten.katachi.intellij.presentation.LoadingState
import me.tbsten.katachi.intellij.presentation.ScreenPhase
import me.tbsten.katachi.intellij.presentation.applyLoadCancelled
import me.tbsten.katachi.intellij.presentation.applyLoadFailed
import me.tbsten.katachi.intellij.presentation.applyLoaded
import me.tbsten.katachi.intellij.presentation.definitionErrorsEventOf
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.module
import java.time.Instant
import kotlin.random.Random

abstract class DefinitionErrorsPropertyTestBase {
    internal val seed = System.getProperty("katachi.pbt.seed")?.toLong() ?: 20261018L

    internal val scale = System.getProperty("katachi.pbt.scale")?.toDouble() ?: 1.0

    internal val config get() = PropTest(seed = seed, iterations = (300 * scale).toInt().coerceAtLeast(1)).toPropTestConfig()

    internal val arch = module(":arch")

    internal val epoch = Instant.parse("2026-10-18T00:00:00Z")

    internal fun mistake(n: Int) = DefinitionErrorModel(arch.id, DefinitionErrorPhase.Processor, "internalDefinitionJson", "me.tbsten.katachi.E$n", "m$n", DeclarationSiteRef("A.kt", n + 1))

    /** What happened, in a form that does not know how [after] is written. */
    internal sealed interface Step {
        data object Start : Step
        data object Ok : Step
        data class Rejected(val count: Int) : Step
        data object FailedOther : Step
        data object Changed : Step
        data object Cancelled : Step
    }

    internal val stepArb: Arb<Step> = arbitrary { rs ->
        when (rs.random.nextInt(6)) {
            0 -> Step.Start
            1 -> Step.Ok
            2 -> Step.Rejected(rs.random.nextInt(1, 4))
            3 -> Step.FailedOther
            4 -> Step.Changed
            else -> Step.Cancelled
        }
    }

    internal fun eventOf(step: Step, at: Instant): DefinitionErrorsEvent = when (step) {
        Step.Start -> DefinitionErrorsEvent.LoadStarted
        Step.Ok -> DefinitionErrorsEvent.LoadOk(at)
        is Step.Rejected -> DefinitionErrorsEvent.LoadRejected(List(step.count, ::mistake), at)
        Step.FailedOther -> DefinitionErrorsEvent.LoadFailedOther
        Step.Changed -> DefinitionErrorsEvent.DefinitionChanged
        Step.Cancelled -> DefinitionErrorsEvent.Cancelled
    }

    /** The answer read off the whole history at once: the last step that finished a load decides, then whether a change followed. */
    internal fun expected(steps: List<Step>): Pair<List<DefinitionErrorModel>, Boolean> {
        val deciding = steps.indexOfLast { it is Step.Ok || it is Step.Rejected }
        val last = steps.getOrNull(deciding) as? Step.Rejected ?: return emptyList<DefinitionErrorModel>() to false
        val changedAfter = steps.drop(deciding + 1).any { it == Step.Changed }
        return List(last.count, ::mistake) to changedAfter
    }

    // --- derived from the sources the tool window goes through ---

    internal fun snapshotList() = listOf(DescriptionSnapshot(arch, null, emptyList(), epoch))

    internal fun rejectedFailure(n: Int) = LoadFailure.Gradle(GradleFailure.DefinitionRejected(listOf(mistake(n)), listOf("m$n")))

    /**
     * What watches the tool window's state as the publisher does: a source for each state it is shown (a state equal to the
     * last one is not shown again, as `distinctUntilChanged` has it), the mistakes moved by the event each pair gives. The
     * states come out of the ViewModel's real transitions, so the banner that a load leaves behind is as it is in the IDE.
     */
    internal class Watcher(arch: KatachiModule, snapshots: List<DescriptionSnapshot>) {
        var state = KatachiScreenState(phase = ScreenPhase.Ready, modules = listOf(arch), snapshots = snapshots)
        var errors = DefinitionErrors.None
        private var last: DefinitionStateSource? = null
        private var tick = 0L

        init {
            see()
        }

        fun see() {
            val source = DefinitionStateSource.of(state, loadStarted = true, loadsWithoutUser = true)
            if (source == last) return
            definitionErrorsEventOf(last, source, Instant.EPOCH.plusSeconds(++tick))?.let { errors = errors.after(it) }
            last = source
        }

        /** The ViewModel's `load()` starts: the old banner stays. */
        fun loadStarts(seen: Boolean = true) {
            state = state.copy(loading = LoadingState(isInitial = false))
            if (seen) see()
        }

        fun loadEnds(newState: KatachiScreenState) {
            state = newState
            see()
        }

        /** The definition's files changed: the publisher marks the mistakes, with no change of the screen's state. */
        fun definitionChanged() {
            errors = errors.after(DefinitionErrorsEvent.DefinitionChanged)
        }
    }

    internal fun Watcher.runLoad(step: Step, number: Int, seen: Boolean) {
        loadStarts(seen)
        loadEnds(
            when (step) {
                Step.Ok -> applyLoaded(state, snapshotList())
                is Step.Rejected -> applyLoadFailed(state, rejectedFailure(number), emptyList())
                Step.FailedOther -> applyLoadFailed(state, LoadFailure.Gradle(GradleFailure.CompilationFailed(listOf("e: x$number"))), emptyList())
                else -> applyLoadCancelled(state)
            },
        )
    }

    // --- P-6: the parser never throws ---

    internal val golden = ContractFixtures.text("authoring/definition-errors.json")

    internal fun damaged(random: Random): String {
        val text = golden
        return when (random.nextInt(5)) {
            0 -> text.take(random.nextInt(text.length))
            1 -> text.drop(random.nextInt(text.length))
            2 -> StringBuilder(text).also { it.setCharAt(random.nextInt(it.length), "{}[]\":,\\\u0000x9".random(random)) }.toString()
            3 -> StringBuilder(text).also { it.insert(random.nextInt(it.length), "\"{[".random(random)) }.toString()
            else -> text.replace(Regex("\"[a-zA-Z]+\":").findAll(text).toList().random(random).value, "\"zzz\":")
        }
    }
}
