package me.tbsten.katachi.intellij.data.json

import me.tbsten.katachi.intellij.model.ConstraintBackend
import me.tbsten.katachi.intellij.model.ConstraintRange
import me.tbsten.katachi.intellij.model.DeclarationSiteRef
import me.tbsten.katachi.intellij.model.DeclarationVerdict
import me.tbsten.katachi.intellij.model.DefinitionProblemKind
import me.tbsten.katachi.intellij.model.LayoutEntryKind
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.testing.DefinitionFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The detailed parts of the definition JSON: mismatches, problems, templates and synthetic entries. */
class DefinitionJsonParserDetailsTest : DefinitionJsonParserTestBase() {
    @Test
    fun `Mismatched の差と 許可元の無い足りない宣言も読める`() {
        val files = future.roles.first().constraints[1].fileDeclarations ?: throw AssertionError("no fileDeclarations")
        assertEquals(2, files.size)
        val first = files.first()
        assertEquals(
            listOf(DeclarationVerdict.Allowed, DeclarationVerdict.Unexpected, DeclarationVerdict.Mismatched),
            first.declarations.map { it.verdict },
        )
        assertEquals(listOf(SourceDeclarationKind.Class, SourceDeclarationKind.Fun, SourceDeclarationKind.Val), first.declarations.map { it.kind })
        assertEquals("modifiers: expected private", first.declarations[2].difference)
        assertEquals("object Companion", first.missing.single().text)
        assertNull(first.missing.single().declaredAt)
        assertEquals("IllegalStateException: boom", files[1].unexplainedReason)
    }

    @Test
    fun `知らない kind と backend と range は未知の値として残り全体は読める`() {
        assertEquals(LayoutEntryKind.Unknown("Hologram"), future.roles[2].layout[3].kind)
        val newer = future.roles[1].constraints[1]
        assertEquals(ConstraintBackend.Unknown("hologram"), newer.backend)
        assertEquals(ConstraintRange.Unknown("Teleport"), newer.range)
        assertEquals("hologram", newer.backend.jsonName)
        assertNull(newer.declaredAt)
    }

    @Test
    fun `problems は種類と文面を読み知らない種類は Unknown にして元の名前を残す`() {
        assertEquals(listOf(DefinitionProblemKind.TemplatePreviewFailed, DefinitionProblemKind.TemplatePreviewFailed), definition.problems.map { it.kind })
        assertEquals(listOf("a.b.Middle", "other.Broken"), definition.problems.map { it.detail })
        assertEquals(listOf(DefinitionProblemKind.ExplanationFailed), explained.problems.map { it.kind })
        assertEquals("Thrower", explained.problems.single().detail)
        assertEquals(listOf(DefinitionProblemKind.ExplanationTruncated, DefinitionProblemKind.Unknown), future.problems.map { it.kind })
        assertEquals(listOf("ExplanationTruncated", "FutureKind"), future.problems.map { it.kindName })
        assertEquals("x", future.problems[1].detail)
        assertEquals(emptyList<Any>(), basic.problems)
    }

    @Test
    fun `problems の declaredAt と exception と 組の失敗の種類を読み 無ければ null`() {
        val basicText = DefinitionFixtures.definitionText("synthetic-definition-basic")
        assertTrue("the fixture ends with an empty problems list", basicText.contains("\"problems\": []"))
        val withSites = basicText.replace(
            "\"problems\": []",
            """"problems": [
              { "kind": "TemplateSetPreviewFailed", "message": "m", "detail": "NewFeature", "declaredAt": { "fileName": "ScreenRole.kt", "line": 7 }, "exception": "x.Y" },
              { "kind": "TemplatePreviewFailed", "message": "m", "detail": "a.B" },
              { "kind": "ExplanationFailed", "message": "m", "detail": null, "declaredAt": null, "exception": null }
            ]""",
        )

        val problems = parse(withSites).definition.problems

        assertEquals(listOf(DefinitionProblemKind.TemplateSetPreviewFailed, DefinitionProblemKind.TemplatePreviewFailed, DefinitionProblemKind.ExplanationFailed), problems.map { it.kind })
        assertEquals(DeclarationSiteRef("ScreenRole.kt", 7), problems[0].declaredAt)
        assertEquals("x.Y", problems[0].exception)
        assertEquals(listOf(null, null), problems.drop(1).map { it.declaredAt })
        assertEquals(listOf(null, null), problems.drop(1).map { it.exception })
    }

    @Test
    fun `templates の部分木は従来のテンプレート読みで読まれる`() {
        val middle = parsed.templates.single { it.summary.template == "a.b.Middle" }
        assertEquals(listOf("name"), middle.summary.captureNames)
        assertEquals(definition.roles.map { it.qualifiedName }, parsed.templates.map { it.summary.template })
    }

    @Test
    fun `generatedAt が時刻でない文字列なら Incompatible でどこかを示す`() {
        val failure = failureOf<KatachiIncompatibleDefinitionJsonException>(text.replaceFirst("2026-10-04T00:30:12Z", "<generatedAt>"))
        assertEquals("generatedAt", failure.location)
        assertTrue(failure.expected, "ISO-8601" in failure.expected)
        assertEquals("string", failure.actual)
    }

    @Test
    fun `katachi が書いた fixture の generatedAt と katachiVersion は決まった実値`() {
        for (name in DefinitionFixtures.definitionNames().filter { it.startsWith("synthetic-") }) {
            val definition = DefinitionFixtures.definition(name)
            assertEquals(name, Instant.parse("2026-10-04T00:30:12Z"), definition.generatedAt)
            assertEquals(name, "0.3.0", definition.katachiVersion)
        }
    }

    @Test
    fun `module の block が注入した entry は synthetic と place の旗を持ち 旗の無い古い JSON は false として読む`() {
        val wildcard = moduleCapture.roles.single { it.qualifiedName == "other.Wildcard" }
        assertEquals(
            listOf(
                Triple("feature/home", false, true),
                Triple("feature/home/build", true, false),
                Triple("feature/home/build.gradle.kts", true, false),
                Triple("feature/home/src", false, false),
            ),
            wildcard.layout.slice(1..4).map { Triple(it.pattern, it.synthetic, it.place) },
        )
        val withoutFlags = text.lines().filterNot { it.trimStart().startsWith("\"synthetic\":") || it.trimStart().startsWith("\"place\":") }
            .joinToString("\n").replace("\"matchedFilesTruncated\": false,", "\"matchedFilesTruncated\": false")
        val old = parse(withoutFlags).definition
        assertTrue(old.roles.flatMap { it.layout }.none { it.synthetic || it.place })
        // A flag that is there but is not a boolean is not "absent": the file is incompatible.
        val wrong = failureOf<KatachiIncompatibleDefinitionJsonException>(text.replaceFirst("\"synthetic\": false", "\"synthetic\": \"no\""))
        assertEquals("roles[0].layout[0].synthetic", wrong.location)
    }

    @Test
    fun `許可された宣言のメンバの判定が読め メンバのキーが無い古い katachi の JSON は空として読む`() {
        val member = """{ "kind": "val", "name": "id", "line": 4, "verdict": "Unexpected", "rules": [], "difference": null, "members": [] }"""
        val withMember = DefinitionFixtures.definitionText("synthetic-definition-explained").replaceFirst("\"members\": []", "\"members\": [$member]")
        val health = parse(withMember).definition.roles.single { it.qualifiedName == "Service" }
            .constraints.first().fileDeclarations!!.single { it.file == "src/service/HealthService.kt" }.declarations.single()
        assertEquals(listOf("id"), health.members.map { it.name })
        assertEquals(DeclarationVerdict.Unexpected, health.members.single().verdict)
        assertEquals(SourceDeclarationKind.Val, health.members.single().kind)
        assertEquals(1, health.violatingMemberCount)
        val oldKatachi = DefinitionFixtures.definitionText("synthetic-definition-explained").replace("\"members\": []", "\"membersRenamed\": []")
        val old = parse(oldKatachi).definition.roles.single { it.qualifiedName == "Service" }
            .constraints.first().fileDeclarations!!.single { it.file == "src/service/HealthService.kt" }.declarations.single()
        assertEquals(emptyList<Any>(), old.members)
    }

    @Test
    fun `package の行と import の判定が読め キーが無い古い katachi の JSON は null として読む`() {
        val text = DefinitionFixtures.definitionText("synthetic-definition-explained")
        fun healthOf(json: String) = parse(json).definition.roles.single { it.qualifiedName == "Service" }
            .constraints.first().fileDeclarations!!.single { it.file == "src/service/HealthService.kt" }
        val health = healthOf(text)
        assertEquals(SourceDeclarationKind.Package, health.packageLine?.kind)
        assertEquals("com.example", health.packageLine?.name)
        assertEquals(1, health.packageLine?.line)
        assertEquals(DeclarationVerdict.Allowed, health.packageLine?.verdict)
        assertEquals(listOf("java.util.List"), health.imports?.map { it.name })
        assertEquals(DeclarationVerdict.Unexpected, health.imports?.single()?.verdict)
        assertEquals(SourceDeclarationKind.Import, health.imports?.single()?.kind)
        val old = healthOf(text.replace("\"packageLine\":", "\"packageLineRenamed\":").replace("\"imports\":", "\"importsRenamed\":"))
        assertNull(old.packageLine)
        assertNull(old.imports)
    }
}
