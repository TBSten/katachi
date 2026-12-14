package me.tbsten.katachi.intellij.data.definition

import me.tbsten.katachi.intellij.model.ConstraintBackend
import me.tbsten.katachi.intellij.model.LayoutEntryKind
import me.tbsten.katachi.intellij.model.MatchOutcome
import me.tbsten.katachi.intellij.testing.DefinitionFixtures
import me.tbsten.katachi.intellij.testing.definitionModel
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.roleModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The matcher over katachi-written fixtures: matched files, ignore, synthetic entries and directories katachi never walks. */
class DefinitionMatcherFixtureTest : DefinitionMatcherTestBase() {
    // --- the fixtures ---

    @Test
    fun `fixture の matchedFiles に入るファイルは照合でも同じ役割で 宣言順で最初に当たる entry に当たる`() {
        val names = DefinitionFixtures.definitionNames()
        assertTrue(names.containsAll(listOf("synthetic-definition-structure", "synthetic-definition-basic", "synthetic-definition-many")))
        for (name in names) {
            val definition = DefinitionFixtures.definition(name)
            val subject = DefinitionMatcher(definition)
            for (role in definition.roles) {
                for (entry in role.layout.filter { it.kind == LayoutEntryKind.File || it.kind == LayoutEntryKind.AnyFile }) {
                    for (file in entry.matchedFiles) {
                        val match = subject.matchFile(file)
                        val chosen = match.matches.firstOrNull { it.role.qualifiedName == role.qualifiedName }
                            ?: throw AssertionError("$name: $file is in ${role.qualifiedName}[${entry.index}].matchedFiles but matched ${match.matches.map { it.role.qualifiedName }} (${match.outcome})")
                        // A role is held by the first `File` entry that names the file, else by the first `anyFile()` one that leaves its directory open.
                        val named = role.layout.firstOrNull { it.kind == LayoutEntryKind.File && KatachiGlob.compile(it.pattern).matches(file) }
                        val open = role.layout.firstOrNull { it.kind == LayoutEntryKind.AnyFile && file.parentPath().isNotEmpty() && KatachiGlob.compile(it.pattern).matches(file.parentPath()) }
                        assertEquals("$name: $file in ${role.qualifiedName}", (named ?: open)?.index, chosen.entry.index)
                    }
                }
            }
            assertEquals("$name: every glob of the fixture compiles", emptyList<Any>(), subject.skippedGlobs)
        }
    }

    @Test
    fun `katachi が書いた basic の UseCase のファイルには制約が付き Model では Subtree の制約が深いファイルにも DirectOnly の制約は直下にだけ付く`() {
        val subject = DefinitionMatcher(DefinitionFixtures.definition("synthetic-definition-basic"))
        val named = subject.matchFile("core/domain/src/main/kotlin/useCase/GetUserUseCase.kt")
        assertEquals(MatchOutcome.Matched, named.outcome)
        assertEquals(listOf("does nothing"), named.constraints.map { it.constraint.name })
        assertEquals(listOf(ConstraintBackend.Custom), named.constraints.map { it.constraint.backend })
        val model = "core/domain/src/main/kotlin/model"
        assertEquals(listOf("the whole role", "only the directory itself"), subject.matchFile("$model/User.kt").constraints.map { it.constraint.name })
        assertEquals(listOf("the whole role"), subject.matchFile("$model/mapper/UserMapper.kt").constraints.map { it.constraint.name })
        assertEquals(emptyList<Any>(), subject.matchFile("settings.gradle.kts").constraints)
    }

    @Test
    fun `katachi が書いた basic の ignore の下は Ignored で 宣言の無いディレクトリは UnexpectedUnder で 知られたディレクトリの中の当たらないファイルは Unexpected`() {
        val subject = DefinitionMatcher(DefinitionFixtures.definition("synthetic-definition-basic"))
        assertEquals("core/domain/build", (subject.matchFile("core/domain/build/classes/Out.class").outcome as MatchOutcome.Ignored).entry.pattern)
        assertEquals(MatchOutcome.UnexpectedUnder("elsewhere"), subject.matchFile("elsewhere/a.kt").outcome)
        assertEquals(MatchOutcome.Unexpected, subject.matchFile("core/domain/mystery.txt").outcome)
        assertTrue(subject.matchFile("core/domain/mystery.txt").nearby.isEmpty().not())
    }

    @Test
    fun `手書きの future fixture の 知らない kind の entry は何にも当たらないが 途中のディレクトリとしては知られる`() {
        val subject = DefinitionMatcher(DefinitionFixtures.definition("handwritten-definition-future"))
        assertEquals(MatchOutcome.Unexpected, subject.matchFile("feature/home/mystery/a.kt").outcome)
        assertTrue(subject.isKnown("feature/home/mystery"))
        // The Docs `File` entry names README.md before the Screen `anyFile()` leaves its directory open.
        assertEquals(listOf("ui.Docs", "ui.Screen"), subject.matchFile("feature/home/ui/README.md").matches.map { it.role.qualifiedName })
    }

    // --- module { } のしかけ（synthetic / place）と katachi が見ないディレクトリ ---

    @Test
    fun `katachi が書いた module の定義でも build_gradle_kts は Matched で build の下は Ignored`() {
        // handwritten-module-capture-definition.json is what katachi 0.3's real task wrote for `":feature:*".module { }`:
        // the injected entries are in it. It is kept by hand since katachi 0.4 removed `.module { }`.
        val subject = DefinitionMatcher(DefinitionFixtures.definition("handwritten-module-capture-definition"))
        for (module in listOf("feature/home", "feature/settings")) {
            val script = subject.matchFile("$module/build.gradle.kts")
            assertEquals(MatchOutcome.Matched, script.outcome)
            assertTrue(script.matches.single().entry.synthetic)
            assertEquals("$module/build", (subject.matchFile("$module/build/classes/Out.class").outcome as MatchOutcome.Ignored).entry.pattern)
            assertTrue(subject.isKnown(module))
            // `feature/home` is known (a place, and the way to its sources): a stray file there is Unexpected, not "under an unknown directory".
            assertEquals(MatchOutcome.Unexpected, subject.matchFile("$module/mystery.txt").outcome)
        }
        assertEquals(MatchOutcome.UnexpectedUnder("feature/other"), subject.matchFile("feature/other/a.txt").outcome)
    }

    @Test
    fun `synthetic と place の entry を除くと build_gradle_kts は Unexpected で build の下は UnexpectedUnder になる`() {
        // What the definition looked like when the JSON left them out: the answers the check never gives.
        val model = DefinitionFixtures.definition("handwritten-module-capture-definition")
        val withoutInjected = model.copy(roles = model.roles.map { role -> role.copy(layout = role.layout.filterNot { it.synthetic || it.place }) })
        val subject = DefinitionMatcher(withoutInjected)
        assertEquals(MatchOutcome.Unexpected, subject.matchFile("feature/home/build.gradle.kts").outcome)
        assertEquals(MatchOutcome.UnexpectedUnder("feature/home/build"), subject.matchFile("feature/home/build/classes/Out.class").outcome)
    }

    @Test
    fun `git のディレクトリの下は どの深さでも katachi が見ないので NotWalked`() {
        assertEquals(MatchOutcome.NotWalked(".git"), matcher.matchFile(".git/HEAD").outcome)
        val notWalked = matcher.matchFile("core/.git/objects/x")
        assertEquals(MatchOutcome.NotWalked("core/.git"), notWalked.outcome)
        assertEquals(emptyList<Any>(), notWalked.matches)
        assertEquals(emptyList<Any>(), notWalked.nearby)
    }

    @Test
    fun `git がファイルでも NotWalked`() {
        // A worktree or a submodule has a `.git` file where the directory would be; katachi skips it by name before asking what it is.
        assertEquals(MatchOutcome.NotWalked(".git"), matcher.matchFile(".git").outcome)
        val inModule = matcher.matchFile("core/.git")
        assertEquals(MatchOutcome.NotWalked("core/.git"), inModule.outcome)
        assertEquals(emptyList<Any>(), inModule.nearby)
    }

    @Test
    fun `gradle と idea は宣言が無ければ UnexpectedUnder になる`() {
        assertEquals(MatchOutcome.UnexpectedUnder(".idea"), matcher.matchFile(".idea/workspace.xml").outcome)
        assertEquals(MatchOutcome.UnexpectedUnder("core/domain/.gradle"), matcher.matchFile("core/domain/.gradle/caches/x.bin").outcome)
        assertEquals(MatchOutcome.UnexpectedUnder(".gradle"), matcher.matchFile(".gradle/8.5/x.lock").outcome)
    }

    @Test
    fun `idea の中に宣言したファイルは Matched になる`() {
        val codeStyle = roleModel("tool.IdeCodeStyle", layoutEntry(".idea", dir), layoutEntry(".idea/codeStyles", dir), layoutEntry(".idea/codeStyles/*.xml"))
        val subject = DefinitionMatcher(definitionModel(codeStyle, useCase))
        val match = subject.matchFile(".idea/codeStyles/Project.xml")
        assertEquals(MatchOutcome.Matched, match.outcome)
        assertEquals(listOf("tool.IdeCodeStyle" to 2), match.matches.map { it.role.qualifiedName to it.entry.index })
        assertEquals(MatchOutcome.Unexpected, subject.matchFile(".idea/codeStyles/notes.txt").outcome)
        assertEquals(MatchOutcome.UnexpectedUnder(".idea/libraries"), subject.matchFile(".idea/libraries/x.xml").outcome)
    }

    @Test
    fun `名前が少し違うディレクトリは見る`() {
        assertEquals(MatchOutcome.Unexpected, matcher.matchFile("core/domain/.gits").outcome)
        assertEquals(MatchOutcome.UnexpectedUnder("core/domain/.github"), matcher.matchFile("core/domain/.github/a.yml").outcome)
    }

    @Test
    fun `階層ごとに見るので ignore の下の git は Ignored で git の下の ignore は NotWalked`() {
        assertEquals("build", (matcher.matchFile("build/.git/x").outcome as MatchOutcome.Ignored).entry.pattern)
        assertEquals(MatchOutcome.NotWalked(".git"), matcher.matchFile(".git/build/x").outcome)
    }

    @Test
    fun `git より上に宣言されていない階層があれば そこで止まって UnexpectedUnder`() {
        // katachi's walk reaches `zzz` first and reports it; it never gets to `.git` below it.
        val undeclared = matcher.matchFile("zzz/.git/HEAD")
        assertEquals(MatchOutcome.UnexpectedUnder("zzz"), undeclared.outcome)
        assertEquals(emptyList<Any>(), undeclared.matches)
        assertEquals(MatchOutcome.UnexpectedUnder("zzz"), matcher.matchFile("zzz/.git").outcome)
        // Under declared directories `.git` is the stop.
        assertEquals(MatchOutcome.NotWalked("core/domain/.git"), matcher.matchFile("core/domain/.git/x").outcome)
    }
}
