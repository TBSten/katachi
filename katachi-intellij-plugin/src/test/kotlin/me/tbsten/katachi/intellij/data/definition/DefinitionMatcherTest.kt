package me.tbsten.katachi.intellij.data.definition

import me.tbsten.katachi.intellij.model.ConstraintBackend
import me.tbsten.katachi.intellij.model.ConstraintRange
import me.tbsten.katachi.intellij.model.LayoutEntryKind
import me.tbsten.katachi.intellij.model.MatchOutcome
import me.tbsten.katachi.intellij.testing.constraintModel
import me.tbsten.katachi.intellij.testing.definitionModel
import me.tbsten.katachi.intellij.testing.layoutEntry
import me.tbsten.katachi.intellij.testing.roleModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of design 4.4, one at a time, over small hand-built definitions and the definitions katachi wrote (`contract/definition`). */
class DefinitionMatcherTest : DefinitionMatcherTestBase() {
    @Test
    fun `Fileの glob に当たるファイルは役割と entry が決まり Matched になる`() {
        val match = matcher.matchFile("core/domain/useCase/GetUserUseCase.kt")
        assertEquals(MatchOutcome.Matched, match.outcome)
        assertEquals(listOf("domain.UseCase" to 1), match.matches.map { it.role.qualifiedName to it.entry.index })
        assertEquals(emptyList<Any>(), match.nearby)
    }

    @Test
    fun `役割の中では宣言順で最初に当たった entry だけが残る`() {
        // Entry 1 and entry 2 of UseCase both match; the first wins, and the role is listed once.
        assertEquals(listOf("domain.UseCase" to 1), matcher.roles("core/domain/useCase/GetUserUseCase.kt"))
        assertEquals(listOf("domain.UseCase" to 2), matcher.roles("core/domain/useCase/helper.kt"))
    }

    @Test
    fun `AnyFile は直下のファイルだけを役割のものにする`() {
        assertEquals(listOf("ui.Screen" to 2), matcher.roles("feature/home/ui/HomeScreen.kt"))
        val deeper = matcher.matchFile("feature/home/ui/sub/Deep.kt")
        assertEquals(emptyList<Any>(), deeper.matches)
        assertEquals(MatchOutcome.UnexpectedUnder("feature/home/ui/sub"), deeper.outcome)
    }

    @Test
    fun `ファイル名で当たる役割が先で ディレクトリを開けているだけの役割はその後ろに並ぶ`() {
        // Screen is declared before Docs, but Docs names the file and Screen only leaves the directory open.
        assertEquals(listOf("ui.Docs" to 0, "ui.Screen" to 2), matcher.roles("feature/home/ui/README.md"))
    }

    @Test
    fun `当たった役割の制約のうち被覆に入るものだけが付く`() {
        val covered = matcher.matchFile("core/domain/useCase/GetUserUseCase.kt")
        assertEquals(listOf("invoke"), covered.constraints.map { it.constraint.name })
        val uncovered = matcher.matchFile("core/domain/useCase/helper.kt")
        assertEquals(emptyList<String?>(), uncovered.constraints.map { it.constraint.name })
        val direct = matcher.matchFile("feature/home/ui/HomeScreen.kt")
        assertEquals(listOf("direct"), direct.constraints.map { it.constraint.name })
    }

    @Test
    fun `DirectOnly の制約は被覆に書かれた直下のファイルだけに付き 深いファイルには付かない`() {
        val role = roleModel(
            "x.Role",
            layoutEntry("x/**"),
            constraints = listOf(constraintModel("direct", range = ConstraintRange.DirectOnly, files = listOf("x/*.kt"), entryIndices = listOf(0))),
        )
        val subject = DefinitionMatcher(definitionModel(role))
        assertEquals(listOf("direct"), subject.matchFile("x/Top.kt").constraints.map { it.constraint.name })
        assertEquals(emptyList<String?>(), subject.matchFile("x/y/Deep.kt").constraints.map { it.constraint.name })
        assertEquals(listOf("x.Role"), subject.matchFile("x/y/Deep.kt").matches.map { it.role.qualifiedName })
    }

    @Test
    fun `覆う glob が壊れた制約は外して残りの答えは出す`() {
        val broken = roleModel("x.Broken", layoutEntry("x/*.kt"), constraints = listOf(constraintModel("bad", files = listOf("x/Foo[.kt")), constraintModel("good", files = listOf("x/*.kt"))))
        val subject = DefinitionMatcher(definitionModel(broken))
        assertEquals(listOf("good"), subject.matchFile("x/A.kt").constraints.map { it.constraint.name })
        assertEquals(listOf("x/Foo[.kt"), subject.skippedGlobs.map { it.pattern })
    }

    @Test
    fun `entry の glob が壊れていればその entry は照合から外れ記録される`() {
        val broken = roleModel("x.Broken", layoutEntry("x/{a.kt"), layoutEntry("y/*.kt"))
        val subject = DefinitionMatcher(definitionModel(broken))
        assertEquals(listOf("x.Broken" to 1), subject.roles("y/A.kt"))
        assertEquals(emptyList<Any>(), subject.matchFile("x/a.kt").matches)
        assertEquals(listOf("x/{a.kt"), subject.skippedGlobs.map { it.pattern })
    }

    @Test
    fun `ignore の下は役割の entry に当たるファイルでも Ignored で他は見ない`() {
        val match = matcher.matchFile("feature/home/build/classes/Out.kt")
        assertEquals("feature/*/build", (match.outcome as MatchOutcome.Ignored).entry.pattern)
        assertEquals(emptyList<Any>(), match.matches)
        assertEquals(emptyList<Any>(), match.constraints)
        assertEquals(emptyList<Any>(), match.nearby)
        val under = matcher.matchFile("build/out.txt")
        assertEquals("build", (under.outcome as MatchOutcome.Ignored).entry.pattern)
    }

    @Test
    fun `ignore と同じ名前のファイルは祖先ではないので Ignored にならない`() {
        // `build` is ignored as a directory; the file `build.gradle.kts` has no ancestor named build.
        assertEquals(listOf("gradle.Root" to 0), matcher.roles("build.gradle.kts"))
    }

    @Test
    fun `知られたディレクトリの中の当たらないファイルは Unexpected で近い役割が付く`() {
        val match = matcher.matchFile("core/domain/Stray.kt")
        assertEquals(MatchOutcome.Unexpected, match.outcome)
        assertEquals(listOf("domain.UseCase" to "core/domain/useCase"), match.nearby.map { it.role.qualifiedName to it.directory })
    }

    @Test
    fun `どの役割も宣言していないディレクトリの下は最初のその階層で UnexpectedUnder`() {
        val match = matcher.matchFile("core/data/impl/Repo.kt")
        assertEquals(MatchOutcome.UnexpectedUnder("core/data"), match.outcome)
        // `core` is known (on the way to core/domain), `core/data` is not.
        assertEquals(listOf("domain.UseCase" to "core/domain/useCase"), match.nearby.map { it.role.qualifiedName to it.directory })
    }

    @Test
    fun `プロジェクトルート直下の当たらないファイルは Unexpected で近い役割は無い`() {
        val match = matcher.matchFile("README.md")
        assertEquals(MatchOutcome.Unexpected, match.outcome)
        assertEquals(emptyList<Any>(), match.nearby)
        assertEquals(MatchOutcome.UnexpectedUnder("zzz"), matcher.matchFile("zzz/a/b.txt").outcome)
        assertEquals(emptyList<Any>(), matcher.matchFile("zzz/a/b.txt").nearby)
    }

    @Test
    fun `isKnown は宣言されたディレクトリとその途中を知っていて isIgnored は ignore だけ`() {
        assertTrue(matcher.isKnown("core"))
        assertTrue(matcher.isKnown("core/domain/useCase"))
        assertTrue(matcher.isKnown("feature/anything"))
        assertTrue(!matcher.isKnown("core/data"))
        assertTrue(matcher.isIgnored("feature/x/build"))
        assertTrue(!matcher.isIgnored("feature/x"))
    }

    @Test
    fun `Unknown の kind の entry は何にも当たらないが途中のディレクトリとしては知られる`() {
        val subject = DefinitionMatcher(definitionModel(roleModel("x.Future", layoutEntry("future/*/thing", LayoutEntryKind.Unknown("Hologram")))))
        assertEquals(emptyList<Any>(), subject.matchFile("future/a/thing").matches)
        assertTrue(subject.isKnown("future/a/thing"))
        assertEquals(MatchOutcome.Unexpected, subject.matchFile("future/a/other.kt").outcome)
    }

    @Test
    fun `未知の backend の制約も被覆に入れば付く`() {
        val future = roleModel("x.Future", layoutEntry("x/*.kt"), constraints = listOf(constraintModel("f", backend = ConstraintBackend.Unknown("hologram"), files = listOf("x/*.kt"))))
        assertEquals(listOf("f"), DefinitionMatcher(definitionModel(future)).matchFile("x/A.kt").constraints.map { it.constraint.name })
    }
}
