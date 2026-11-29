package me.tbsten.katachi.test.konsist.declarations

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import me.tbsten.katachi.test.pbt.chance
import me.tbsten.katachi.test.pbt.inserting
import me.tbsten.katachi.test.pbt.pick
import me.tbsten.katachi.test.pbt.pickOrNull

/**
 * The judging over random allow lists (plan P1, properties 1 to 6; property 7 is
 * `KtFileContentPerFilePropertySpec`): a source that follows its allow list passes, and each single
 * change to it -- a declaration, an import or the package added, removed or changed -- is reported
 * exactly once, or not at all where `allow(anythingElse)` or a line allows it. A kind no line is
 * written for allows nothing (deny by default), so a change there is reported too.
 *
 * A case is an allow list and a source made together (`KtFileContentArbs*SpecSupport.kt`). What a
 * change should give is said from how the case was made and from tables written by hand, not by
 * judging it a second way. The trials are few by default; `-Pkatachi.pbt.scale=N` runs N times as
 * many and `-Pkatachi.pbt.seed=N` another seed (`KtFileContentPbtSpecSupport.kt`).
 */
class KtFileContentPropertySpec : FreeSpec({
    "沿うソースは違反 0 件" {
        checkCases("conforming", seedOffset = 0) { case, _ -> judgedCase(case).shouldBeEmpty() }
    }

    "列挙していない宣言を 1 つ足すと、その 1 件だけ（行を書いていない一覧でも）。anythingElse が許す一覧や、anythingElse が許したクラスのメンバなら 0 件" {
        checkCases("extra declaration", seedOffset = 1) { case, random ->
            val list = random.pick(case.lists())
            val kind = random.pick(if (list.path.isEmpty()) GenKind.entries else GenKind.entries - GenKind.TypeAlias)
            val extra = extraDeclaration(kind, random.nextInt(100))
            val rules = list.rules
            val expected = if (rules == null || rules.anythingElse.any { it.allowsPlain }) emptyList() else listOf(list.qualified(extra.name))
            val changed = case.updateList(list.path) { random.inserting(it, extra) }
            withClue(clueOf("added ${list.qualified(extra.name)}", changed)) {
                judgedCase(changed).map(::keyOf) shouldBe expected
            }
        }
    }

    "必須の宣言を 1 つ消すと、足りないが 1 件" {
        checkCases("missing declaration", seedOffset = 2, generate = { genCase(GenOptions(declarations = true)) }) { case, random ->
            val (list, index) = random.pickOrNull(requiredInstancesOf(case)) ?: return@checkCases
            val removed = list.declarations[index]
            val changed = case.updateList(list.path) { it.filterIndexed { i, _ -> i != index } }
            withClue(clueOf("removed ${list.qualified(removed.name)}", changed)) {
                val found = judgedCase(changed)
                found.map(::keyOf) shouldBe listOf(list.qualified(removed.name))
                found.single() shouldContain " | Missing: "
            }
        }
    }

    "* を含む required の行に当たる宣言を全部消すと、足りないが 1 件。1 つでも残れば 0 件" {
        checkCases("missing pattern", seedOffset = 12, generate = { genCase(GenOptions(declarations = true)) }) { case, random ->
            val (list, lineIndex) = random.pickOrNull(requiredPatternLinesOf(case)) ?: return@checkCases
            val line = list.rules?.lines?.get(lineIndex) ?: return@checkCases
            val made = list.declarations.indices.filter { list.declarations[it].origin == lineIndex }
            val keepOne = made.size > 1 && random.chance(50)
            val removed = if (keepOne) made.drop(1).toSet() else made.toSet()
            val changed = case.updateList(list.path) { it.filterIndexed { i, _ -> i !in removed } }
            val key = list.qualified(line.name.fillIn(case.fileName))
            withClue(clueOf("removed ${removed.size} of the ${made.size} declarations of the required line ${line.name}", changed)) {
                val found = judgedCase(changed)
                if (keepOne) {
                    found.shouldBeEmpty()
                } else {
                    found.map(::keyOf) shouldBe listOf(key)
                    found.single() shouldContain " | Missing: "
                }
            }
        }
    }

    "宣言の 1 か所（修飾子・アノテーション・親の型・型・引数・戻り値・種類）を変えると 1 件だけで、違うところを名指しする" {
        checkCases("one change", seedOffset = 3, generate = { genCase(GenOptions(declarations = true)) }) { case, random ->
            val (list, index) = random.pickOrNull(requiredInstancesOf(case)) ?: return@checkCases
            val declaration = list.declarations[index]
            val line = list.lineOf(declaration) ?: return@checkCases
            val placement = if (list.path.isEmpty()) GenPlacement.File else GenPlacement.ClassBody
            val change = random.pickOrNull(aspectChangesOf(line, declaration, case.fileName, placement)) ?: return@checkCases
            val changed = case.replaceDeclaration(list.path, index, change.changed)
            val key = list.qualified(declaration.name)
            withClue(clueOf("changed $key so that it differs in: ${change.differs}", changed)) {
                val found = judgedCase(changed)
                val own = found.filter { keyOf(it) == key }
                withClue("found: $found") { own.size shouldBe 1 }
                val mismatch = own.single().endsWith(" | Differs in: ${change.differs}")
                // Allowed some other way (allow(anythingElse), a line named *), the line is missing instead.
                val missingWithFound = list.rules?.allowsOtherwise == true && own.single().contains(" | Found: ")
                withClue("found: ${own.single()}") { (mismatch || missingWithFound) shouldBe true }
                // A type taken by another line is judged by that line from then on, and a line without { } allows no
                // member: the members it had are reported too (`Alpha.Charlie`), each as one of its own.
                val others = found - own.toSet()
                if (missingWithFound && declaration.kind.isType) {
                    withClue("found: $found") { others.forEach { keyOf(it) shouldStartWith "$key." } }
                } else {
                    withClue("found: $found") { others.shouldBeEmpty() }
                }
            }
        }
    }

    "禁止の行に当たる宣言を足すと 1 件。許可の行にも当たっても違反" {
        checkCases("prohibited declaration", seedOffset = 4, generate = { genCase(GenOptions(prohibitedDeclaration = true)) }) { case, random ->
            val list = random.pickOrNull(case.lists().filter { list -> list.rules?.lines?.any { it.prohibited } == true }) ?: return@checkCases
            val rules = list.rules ?: return@checkCases
            val line = random.pick(rules.lines.filter { it.prohibited })
            val kind = line.kinds.first()
            val name = if (line.name.startsWith("*")) nameOf(kind, "One") + line.name.removePrefix("*") else line.name.removeSuffix("*") + "One"
            val keywords = line.alternatives.first().keywords
            // In the file, a line named * that allows it in full is put in too, now and then.
            val alsoAllowed = list.path.isEmpty() && random.chance(50)
            val allowing = GenLine(listOf(kind), listOf(GenModifiers(keywords)), name = "*")
            val withRules = if (alsoAllowed) case.copy(declarationRules = GenList(rules.entries + allowing)) else case
            val changed = withRules.updateList(list.path) { random.inserting(it, plainDeclaration(kind, name, keywords, emptyList(), container = null)) }
            withClue(clueOf("added ${list.qualified(name)}" + if (alsoAllowed) " and a line named * that allows it" else "", changed)) {
                val found = judgedCase(changed)
                found.map(::keyOf) shouldBe listOf(list.qualified(name))
                found.single() shouldContain " | Prohibited by: not "
            }
        }
    }

    "禁止の行の except に当たる宣言は禁止されず、許可の行に当たれば通る" {
        checkCases("excepted declaration", seedOffset = 11, generate = { genCase(GenOptions(prohibitedDeclaration = true)) }) { case, random ->
            val lists = case.lists().filter { list -> list.rules?.lines?.any { it.prohibited && it.except.isNotEmpty() } == true }
            val list = random.pickOrNull(lists) ?: return@checkCases
            val rules = list.rules ?: return@checkCases
            val line = random.pick(rules.lines.filter { it.prohibited && it.except.isNotEmpty() })
            val kind = line.kinds.first()
            val keywords = line.alternatives.first().keywords
            val name = line.except.first()
            // In the file, a line named * allows it: nothing is wrong. In a class, it is at most not allowed, never prohibited.
            val allowed = list.path.isEmpty()
            val allowing = GenLine(listOf(kind), listOf(GenModifiers(keywords)), name = "*")
            val withRules = if (allowed) case.copy(declarationRules = GenList(rules.entries + allowing)) else case
            val changed = withRules.updateList(list.path) { random.inserting(it, plainDeclaration(kind, name, keywords, emptyList(), container = null)) }
            withClue(clueOf("added ${list.qualified(name)}, which ${line.name} gives back" + if (allowed) ", and a line named * that allows it" else "", changed)) {
                val found = judgedCase(changed)
                if (allowed) found.shouldBeEmpty() else found.map(::keyOf).filter { it != list.qualified(name) }.shouldBeEmpty()
                found.none { " | Prohibited by: " in it } shouldBe true
            }
        }
    }

    "禁止の import を 1 つ足すと 1 件。許可の行にも当たっても違反" {
        checkCases("prohibited import", seedOffset = 5, generate = { genCase(GenOptions(prohibitedImport = true)) }) { case, random ->
            val line = case.importLines.firstOrNull { it.prohibited } ?: return@checkCases
            val path = random.pick(IMPORT_TABLE.keys.filter { importLineMatches(line.pattern, line.except, it) })
            val alsoAllowed = random.chance(50) && case.importLines.none { it.pattern == "**" }
            val withRules = if (alsoAllowed) case.copy(importLines = case.importLines + GenImportLine("**")) else case
            val changed = withRules.copy(imports = random.inserting(withRules.imports, GenImport(path)))
            withClue(clueOf("imported $path" + if (alsoAllowed) " and allowed **" else "", changed)) {
                val found = judgedCase(changed)
                found.map(::keyOf) shouldBe listOf("import $path")
                found.single() shouldContain "Prohibited by: not import ${line.pattern}"
            }
        }
    }

    "except で禁止から外した import は、許可の行に当たるときだけ通る" {
        checkCases("excepted import", seedOffset = 6, generate = { genCase(GenOptions(exceptImport = true)) }) { case, random ->
            val line = case.importLines.firstOrNull { it.prohibited && it.except.isNotEmpty() } ?: return@checkCases
            val path = IMPORT_TABLE.keys.first { line.pattern in IMPORT_TABLE.getValue(it) && !importLineMatches(line.pattern, line.except, it) }
            if (case.imports.any { it.path == path }) return@checkCases
            val changed = case.copy(imports = random.inserting(case.imports, GenImport(path)))
            val expected = if (importAllowed(case.importLines, path)) emptyList() else listOf("import $path")
            withClue(clueOf("imported $path", changed)) { judgedCase(changed).map(::keyOf) shouldBe expected }
        }
    }
})
