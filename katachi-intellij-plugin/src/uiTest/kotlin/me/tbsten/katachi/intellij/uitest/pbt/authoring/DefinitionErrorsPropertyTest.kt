package me.tbsten.katachi.intellij.uitest.pbt.authoring

import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.runBlocking
import me.tbsten.katachi.intellij.data.json.parseDefinitionErrorsJson
import me.tbsten.katachi.intellij.model.DefinitionErrors
import me.tbsten.katachi.intellij.model.DefinitionErrorsEvent
import me.tbsten.katachi.intellij.model.after
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Paths
import kotlin.random.Random

/**
 * The mistakes of the definition over sequences of what happens to a load (ide-authoring design 2.3, P-1), and the reading
 * of `definition-errors.json` over damaged copies of katachi's golden (P-6).
 *
 * - a mistake is present only when the last load that finished was rejected, and then it is exactly that load's
 * - a load starting, a cancel and a failure of another kind change nothing
 * - it is stale only when the definition changed after the rejected load, and a load that reads the definition clears it
 * - the same holds when the events are derived from the states the ViewModel's real transitions give, with the loading
 * state sometimes never seen and the definition changing between loads; a cancel after a save stays stale
 * - no damaged file makes the parser throw
 */
class DefinitionErrorsPropertyTest : DefinitionErrorsPropertyTestBase() {
    // covers: 定義の誤りの遷移 (P-1)
    @Test
    fun `誤りは最後に終わった読み込みが拒否だったときだけ その読み込みの分があり 変更があれば古いと印が付く`() = runBlocking<Unit> {
        checkAll(config, Arb.list(stepArb, 0..30)) { steps ->
            var state = DefinitionErrors.None
            steps.forEachIndexed { index, step ->
                state = state.after(eventOf(step, epoch.plusSeconds(index.toLong())))
                val (errors, stale) = expected(steps.take(index + 1))
                assertEquals("$steps at $index", errors, state.errors)
                assertEquals("$steps at $index", stale, state.stale)
            }
        }
    }

    // covers: 定義の誤りの遷移 (P-1)
    @Test
    fun `読み込みの開始と取り消しと別の失敗は 値を変えない`() = runBlocking<Unit> {
        checkAll(config, Arb.list(stepArb, 0..20)) { steps ->
            val state = steps.foldIndexed(DefinitionErrors.None) { index, acc, step -> acc.after(eventOf(step, epoch.plusSeconds(index.toLong()))) }
            for (neutral in listOf(DefinitionErrorsEvent.LoadStarted, DefinitionErrorsEvent.Cancelled, DefinitionErrorsEvent.LoadFailedOther)) {
                assertEquals("$steps $neutral", state, state.after(neutral))
            }
        }
    }

    // covers: 定義の誤りの遷移 (P-1)
    @Test
    fun `読み込みの終わりを Rejected が拒否した時刻で持ち 変更の合図は時刻を動かさない`() = runBlocking<Unit> {
        checkAll(config, Arb.int(1..3)) { count ->
            val rejected = DefinitionErrors.None.after(DefinitionErrorsEvent.LoadRejected(List(count, ::mistake), epoch))
            assertEquals(epoch, rejected.readAt)
            val changed = rejected.after(DefinitionErrorsEvent.DefinitionChanged)
            assertEquals(epoch, changed.readAt)
            assertEquals(true, changed.stale)
            assertEquals(rejected.errors, changed.errors)
        }
    }

    // covers: 定義の誤りの遷移 (P-1)
    @Test
    fun `ツールウィンドウの本物の遷移の列から導いた合図でも 誤りと古い印は 履歴から読んだ答えと一致する`() = runBlocking<Unit> {
        // A load (seen or merged into its end), or a change of the definition between loads.
        val opArb = arbitrary { rs ->
            val seen = rs.random.nextInt(4) != 0
            when (rs.random.nextInt(5)) {
                0 -> Step.Ok to seen
                1 -> Step.Rejected(1) to seen
                2 -> Step.FailedOther to seen
                3 -> Step.Cancelled to seen
                else -> Step.Changed to true
            }
        }
        checkAll(config, Arb.list(opArb, 1..14)) { ops ->
            val watcher = Watcher(arch, snapshotList())
            val history = mutableListOf<Step>()
            ops.forEachIndexed { index, (step, seen) ->
                // Each rejection differs from every other, so that a state equal to the last (not shown again) is never one that matters.
                val number = index + 1
                when (step) {
                    Step.Changed -> watcher.definitionChanged()
                    else -> watcher.runLoad(step, number, seen)
                }
                history += if (step is Step.Rejected) Step.Rejected(number) else step
                val rejectedNumber = (history.lastOrNull { it is Step.Ok || it is Step.Rejected } as? Step.Rejected)?.count
                val (expectedErrors, expectedStale) = expected(history).let { (errors, stale) ->
                    (if (rejectedNumber == null) emptyList() else listOf(mistake(rejectedNumber))) to stale
                }
                assertEquals("$ops at $index", expectedErrors, watcher.errors.errors)
                assertEquals("$ops at $index (stale)", expectedStale, watcher.errors.stale)
            }
        }
    }

    // covers: 定義の誤りの遷移 (P-1)
    @Test
    fun `拒否のあと定義を保存し 次の読み込みを取り消しても 誤りは古いままで 新しい誤りとして入り直さない`() {
        val watcher = Watcher(arch, snapshotList())
        watcher.runLoad(Step.Rejected(1), 1, seen = true)
        val rejected = watcher.errors
        assertEquals(false, rejected.stale)

        watcher.definitionChanged()
        watcher.runLoad(Step.Cancelled, 2, seen = true)

        assertEquals(rejected.errors, watcher.errors.errors)
        assertEquals(true, watcher.errors.stale)
    }

    // covers: 定義の誤りの遷移 (P-1)
    @Test
    fun `読み込み中の状態を見逃して拒否の失敗だけが現れても 1回だけ拒否として扱う`() {
        val watcher = Watcher(arch, snapshotList())
        watcher.runLoad(Step.Rejected(1), 1, seen = false)
        assertEquals(listOf(mistake(1)), watcher.errors.errors)
        val readAt = watcher.errors.readAt
        watcher.see()
        assertEquals(readAt, watcher.errors.readAt)
    }

    // covers: 定義の誤りの遷移 (P-1)
    @Test
    fun `読み込み中の状態を見逃して成功だけが現れても 前の誤りは消える`() {
        val watcher = Watcher(arch, snapshotList())
        watcher.runLoad(Step.Rejected(1), 1, seen = true)

        watcher.runLoad(Step.Ok, 2, seen = false)

        assertEquals(DefinitionErrors.None, watcher.errors)
    }

    // covers: 誤りの JSON のパーサ (P-6)
    @Test
    fun `壊した golden をどう読ませても 例外は外に出ず 読めた場合は誤りの列か null`() = runBlocking<Unit> {
        checkAll(config, Arb.long()) { s ->
            val text = damaged(Random(s))
            // Reaching here is the property: the parser answered, with a list or with null.
            parseDefinitionErrorsJson(text, Paths.get("/fixture/definition-errors.json"), arch.id)
        }
    }

    // covers: 誤りの JSON のパーサ (P-6)
    @Test
    fun `golden はそのままなら必ず読める`() {
        assertEquals(2, parseDefinitionErrorsJson(golden, Paths.get("/fixture/definition-errors.json"), arch.id)?.size)
    }
}
