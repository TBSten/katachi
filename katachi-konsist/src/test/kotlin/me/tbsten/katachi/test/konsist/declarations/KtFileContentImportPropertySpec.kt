package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlin.random.Random
import me.tbsten.katachi.test.pbt.chance
import me.tbsten.katachi.test.pbt.inserting
import me.tbsten.katachi.test.pbt.pick
import me.tbsten.katachi.test.pbt.pickOrNull

/** Property-based checks of imports, the package and the order of lines. */
class KtFileContentImportPropertySpec : FreeSpec({
    "どの許可の行にも当たらない import を足すと 1 件。import の行を書いていなくても 1 件" {
        checkCases("unlisted import", seedOffset = 7) { case, random ->
            val path = random.pick(listOf("org.other.Thing", "com.exampleplus.Thing", "kotlin.time.Duration"))
            if (case.imports.any { it.path == path }) return@checkCases
            val changed = case.copy(imports = random.inserting(case.imports, GenImport(path)))
            val expected = if (importAllowed(case.importLines, path)) emptyList() else listOf("import $path")
            withClue(clueOf("imported $path", changed)) { judgedCase(changed).map(::keyOf) shouldBe expected }
        }
    }

    "* の無い import の行に当たる import を消しても 0 件。import の行は許すだけ" {
        val generate: Random.() -> GenCase = { generateSequence { genCase() }.first { case -> case.imports.any { it.path == EXACT_IMPORT } } }
        checkCases("removed import", seedOffset = 8, generate = generate) { case, _ ->
            if (case.imports.none { it.path == EXACT_IMPORT }) return@checkCases
            val changed = case.copy(imports = case.imports.filterNot { it.path == EXACT_IMPORT })
            withClue(clueOf("removed import $EXACT_IMPORT", changed)) { judgedCase(changed).shouldBeEmpty() }
        }
    }

    "package を変えると、許可の行に当たらないか禁止の行に当たれば 1 件。消すと 1 件" {
        val generate: Random.() -> GenCase = { generateSequence { genCase() }.first { it.packageLines.isNotEmpty() } }
        checkCases("package", seedOffset = 9, generate = generate) { case, random ->
            if (case.packageLines.isEmpty()) return@checkCases
            val packageName = random.pickOrNull(PACKAGE_TABLE.keys.filter { it != case.packageName }.takeIf { random.chance(80) }.orEmpty())
            val expected = when {
                packageName == null -> listOf("package (none)")
                packageAllowed(case.packageLines, packageName) -> emptyList()
                else -> listOf("package $packageName")
            }
            val changed = case.copy(packageName = packageName)
            withClue(clueOf("changed the package to ${packageName ?: "none"}", changed)) { judgedCase(changed).map(::keyOf) shouldBe expected }
        }
    }

    "宣言・メンバ・import の順を入れ替え、空行やコメントを入れても、行番号のほかは同じ結果" {
        checkCases("order and noise", seedOffset = 10) { case, random ->
            val changed = random.changeSome(case)
            val plain = judgedCase(changed).map(::withoutLineNumbers).sorted()
            val reordered = changed.shuffled(random)
            val noisy = sourceOf(reordered, noise = Random(random.nextLong()))
            withClue("the source before:\n${sourceOf(changed)}\nreordered, with comments:\n$noisy") {
                judged(noisy, reordered.path) { writeCase(reordered) }.map(::withoutLineNumbers).sorted() shouldBe plain
            }
        }
    }
})
