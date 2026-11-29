package me.tbsten.katachi.test.konsist.declarations

import kotlin.random.Random
import me.tbsten.katachi.test.pbt.PBT_SEED
import me.tbsten.katachi.test.pbt.checkTrials
import me.tbsten.katachi.test.pbt.inserting
import me.tbsten.katachi.test.pbt.pbtTrials
import me.tbsten.katachi.test.pbt.pick
import me.tbsten.katachi.test.pbt.pickOrNull

/** Trials per judging property unless `-Pkatachi.pbt.scale` says otherwise: each parses one or two files. */
internal const val KT_FILE_CONTENT_PROPERTY_DEFAULT_TRIALS: Int = 300

/** One trial: a case, and the seed of the choices a property makes on it (what to add, remove or change). */
internal data class Trial(val case: GenCase, val choices: Long)

internal fun checkCases(
    property: String,
    seedOffset: Long,
    generate: Random.() -> GenCase = { genCase() },
    check: (GenCase, Random) -> Unit,
) = checkTrials(
    property = property,
    trials = pbtTrials(KT_FILE_CONTENT_PROPERTY_DEFAULT_TRIALS),
    seed = PBT_SEED + seedOffset,
    generate = { random -> Trial(random.generate(), random.nextLong()) },
    shrinks = { trial -> trial.case.shrinks().map { Trial(it, trial.choices) } },
    describe = { trial -> "choices: ${trial.choices}\n" + describeCase(trial.case) },
    check = { trial -> check(trial.case, Random(trial.choices)) },
)

internal fun clueOf(what: String, changed: GenCase): String = "$what\nthe source judged:\n${sourceOf(changed)}"

/**
 * The declarations, with their lists, that a required line named in full was made for: the one
 * declaration of that name. A required line with `*` may have several, see [requiredPatternLinesOf].
 */
internal fun requiredInstancesOf(case: GenCase): List<Pair<ListRef, Int>> = case.lists().flatMap { list ->
    list.declarations.indices.filter { index ->
        list.lineOf(list.declarations[index])?.let { it.isRequired && '*' !in it.name } == true
    }.map { list to it }
}

/** The required lines with `*` in their name, with their lists and their index among the list's lines. */
internal fun requiredPatternLinesOf(case: GenCase): List<Pair<ListRef, Int>> = case.lists().flatMap { list ->
    list.rules?.lines.orEmpty().withIndex().filter { (_, line) -> line.isRequired && '*' in line.name }.map { list to it.index }
}

/** Whether the package lines allow [packageName] in a file whose directory names another package. */
internal fun packageAllowed(lines: List<GenPackageLine>, packageName: String): Boolean {
    val matching = PACKAGE_TABLE.getValue(packageName)
    if (lines.any { it.prohibited && it.pattern in matching }) return false
    return lines.any { !it.prohibited && it.pattern != null && it.pattern in matching }
}

/** [case] with up to three of the changes the properties above make, so that the judging has something to say. */
internal fun Random.changeSome(case: GenCase): GenCase {
    var changed = case
    repeat(nextInt(0, 4)) {
        changed = when (nextInt(3)) {
            0 -> {
                val list = pick(changed.lists())
                val kind = pick(if (list.path.isEmpty()) GenKind.entries else GenKind.entries - GenKind.TypeAlias)
                changed.updateList(list.path) { inserting(it, extraDeclaration(kind, nextInt(1000))) }
            }
            1 -> pickOrNull(requiredInstancesOf(changed))?.let { (list, index) ->
                changed.updateList(list.path) { it.filterIndexed { i, _ -> i != index } }
            } ?: changed
            else -> pickOrNull(requiredInstancesOf(changed))?.let { (list, index) ->
                val declaration = list.declarations[index]
                val line = list.lineOf(declaration)
                val placement = if (list.path.isEmpty()) GenPlacement.File else GenPlacement.ClassBody
                line?.let { pickOrNull(aspectChangesOf(it, declaration, changed.fileName, placement)) }
                    ?.let { changed.replaceDeclaration(list.path, index, it.changed) }
            } ?: changed
        }
    }
    return changed
}
