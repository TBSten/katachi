package me.tbsten.katachi.intellij.ide.gutter

import com.intellij.util.ui.EmptyIcon
import me.tbsten.katachi.intellij.model.DeclarationVerdict
import me.tbsten.katachi.intellij.model.SourceDeclarationKind
import me.tbsten.katachi.intellij.testing.GutterFixtures
import me.tbsten.katachi.intellij.testing.declarationModel
import me.tbsten.katachi.intellij.testing.fileRoles

/** V2 of the gutter's P1: the ◆ the real daemon draws for what the fake definition says (design 2.1, 2.2, 2.6). */
internal class DeclarationLineMarkerTest : DeclarationLineMarkerTestBase() {
    fun `test 許可されたクラスのメンバの名前にも 許可した行を言う ◆ が付く`() {
        val answer = serviceWithMembers(
            declarationModel(SourceDeclarationKind.Val, "healthRepository", 8, rules = listOf(memberRule)),
            declarationModel(SourceDeclarationKind.Fun, "currentHealth", 10, rules = listOf(functionRule)),
        )
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), answer)
        val marks = drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)
        assertEquals(
            listOf(
                Triple(7, "HealthService", "katachi: domain.Service — allowed by class HealthService (ServiceRole.kt:80)"),
                Triple(8, "healthRepository", "katachi: domain.Service — allowed by private val healthRepository (ServiceRole.kt:81)"),
                Triple(10, "currentHealth", "katachi: domain.Service — allowed by fun currentHealth (ServiceRole.kt:82)"),
            ),
            marks.map { Triple(it.line, it.leaf, it.tooltip) },
        )
        assertTrue(marks.all { it.isLeaf && it.hasMenu })
    }

    fun `test 許されないメンバと まだ計算していないメンバを言い分ける`() {
        val answer = serviceWithMembers(declarationModel(SourceDeclarationKind.Val, "healthRepository", 8, DeclarationVerdict.Unexpected))
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), answer)
        val marks = drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)
        assertEquals(listOf("HealthService", "healthRepository", "currentHealth"), marks.map { it.leaf })
        assertEquals(
            listOf(
                "katachi: domain.Service — allowed by class HealthService (ServiceRole.kt:80), 1 member is rejected by the check",
                "katachi: domain.Service — no line in ktFileContent allows this (UnsatisfiedFileConstraint in the check)",
                "katachi: domain.Service — not computed yet. Reload Definition.",
            ),
            marks.map { it.tooltip },
        )
    }

    fun `test 許されない宣言の ◆ だけが赤い 違反のメンバを持つだけの class と まだ計算していない宣言は 青いまま`() {
        val answer = serviceWithMembers(declarationModel(SourceDeclarationKind.Val, "healthRepository", 8, DeclarationVerdict.Unexpected))
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), answer)
        drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)
        val icons = collectedInfos(myFixture.file).sortedBy { it.startOffset }.map { it.element?.text to it.icon }
        assertEquals(
            listOf("HealthService" to KatachiIcons.gutter, "healthRepository" to KatachiIcons.gutterRejected, "currentHealth" to KatachiIcons.gutter),
            icons,
        )
        assertFalse("both pictures are in the plugin", listOf(KatachiIcons.gutter, KatachiIcons.gutterRejected).any { it is EmptyIcon })
    }

    fun `test メンバの説明を持たない古い定義では メンバに ◆ を付けない`() {
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        assertEquals(listOf("HealthService"), drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT).map { it.leaf })
    }

    fun `test 宣言を縛らない Role のファイルでは メンバにも ◆ を付けない`() {
        ready("HealthRepository.kt", fileRoles(GutterFixtures.REPOSITORY_PATH, repository))
        assertEquals(listOf("HealthRepository"), drawn("HealthRepository.kt", GutterFixtures.HEALTH_REPOSITORY_KT).map { it.leaf })
    }

    fun `test package の行には許した行を言う ◆ が付き 違反の import にも付く 許された import には付かない`() {
        val answer = serviceWithHeader(
            declarationModel(SourceDeclarationKind.Import, "com.example.model.Health", 3, rules = listOf(importRule)),
            declarationModel(SourceDeclarationKind.Import, "com.example.repository.HealthRepository", 4, DeclarationVerdict.Prohibited, rules = listOf(importRule)),
            packageLine = declarationModel(SourceDeclarationKind.Package, "com.example.service", 1, rules = listOf(packageRule)),
        )
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), answer)

        val marks = drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)

        assertEquals(
            listOf(
                Triple(1, "package", "katachi: domain.Service — allowed by package com.example.** (ServiceRole.kt:70)"),
                Triple(4, "import", "katachi: domain.Service — prohibited by import com.example.** (ServiceRole.kt:71)"),
                Triple(7, "HealthService", "katachi: domain.Service — allowed by class HealthService (ServiceRole.kt:80)"),
            ),
            marks.map { Triple(it.line, it.leaf, it.tooltip) },
        )
        assertTrue(marks.all { it.isLeaf && it.hasMenu })
    }

    fun `test import が全部許されていれば 先頭の import に 1 つだけ ◆ が付く`() {
        val answer = serviceWithHeader(
            declarationModel(SourceDeclarationKind.Import, "com.example.model.Health", 3, rules = listOf(importRule)),
            declarationModel(SourceDeclarationKind.Import, "com.example.repository.HealthRepository", 4, rules = listOf(importRule)),
        )
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), answer)

        val marks = drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)

        assertEquals(listOf(3 to "import", 7 to "HealthService"), marks.map { it.line to it.leaf })
        assertEquals("katachi: domain.Service — allowed by import com.example.** (ServiceRole.kt:71)", marks.first().tooltip)
    }

    fun `test 先頭の import が違反なら その import の ◆ だけで 許された import の代表は付けない`() {
        val answer = serviceWithHeader(
            declarationModel(SourceDeclarationKind.Import, "com.example.model.Health", 3, DeclarationVerdict.Unexpected),
            declarationModel(SourceDeclarationKind.Import, "com.example.repository.HealthRepository", 4, rules = listOf(importRule)),
        )
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), answer)

        val marks = drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)

        assertEquals(listOf(3 to "import", 7 to "HealthService"), marks.map { it.line to it.leaf })
        assertEquals("katachi: domain.Service — no line in ktFileContent allows this (UnsatisfiedFileConstraint in the check)", marks.first().tooltip)
    }

    fun `test package と import の判定を持たない古い定義では package にも import にも ◆ を付けない`() {
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        assertEquals(listOf(7 to "HealthService"), drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT).map { it.line to it.leaf })
    }

    fun `test 宣言を縛る Role のファイルでは 宣言の名前に許可した行を言う ◆ が付く`() {
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        val marks = drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)
        assertEquals(
            listOf(DrawnMark(7, "HealthService", "katachi: domain.Service — allowed by class HealthService (ServiceRole.kt:80)", isLeaf = true, hasMenu = true)),
            marks,
        )
    }

    fun `test 宣言ごとに 許されない宣言と まだ計算していない宣言を言い分ける`() {
        val text = GutterFixtures.HEALTH_SERVICE_KT + "\n\nclass HealthCache\n\nfun helper() = 1\n"
        val unexpected = declarationModel(SourceDeclarationKind.Class, "HealthCache", 13, DeclarationVerdict.Unexpected)
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService(unexpected))
        val marks = drawn(serviceFile, text)
        assertEquals(listOf("HealthService", "HealthCache", "helper"), marks.map { it.leaf })
        assertEquals(
            listOf(
                "katachi: domain.Service — allowed by class HealthService (ServiceRole.kt:80)",
                "katachi: domain.Service — no line in ktFileContent allows this (UnsatisfiedFileConstraint in the check)",
                "katachi: domain.Service — not computed yet. Reload Definition.",
            ),
            marks.map { it.tooltip },
        )
    }

    fun `test 宣言を縛らない Role のファイルには 最初の宣言に Role だけの ◆ が 1 つ`() {
        ready("HealthRepository.kt", fileRoles(GutterFixtures.REPOSITORY_PATH, repository))
        val marks = drawn("HealthRepository.kt", GutterFixtures.HEALTH_REPOSITORY_KT)
        assertEquals(listOf(DrawnMark(5, "HealthRepository", "katachi: data.Repository", isLeaf = true, hasMenu = true)), marks)
    }

    fun `test 宣言の無い kt ファイルでは package の行に 1 つ`() {
        ready("Empty.kt", fileRoles(GutterFixtures.SERVICE_PATH, service), allowedService())
        val marks = drawn("Empty.kt", "// a comment\npackage com.example.service\n")
        assertEquals(listOf(2 to "package"), marks.map { it.line to it.leaf })
    }

    fun `test Role が 2 つなら ◆ は 1 つで 両方の名前を並べる`() {
        ready(serviceFile, fileRoles(GutterFixtures.SERVICE_PATH, service, handler), allowedService())
        val marks = drawn(serviceFile, GutterFixtures.HEALTH_SERVICE_KT)
        assertEquals(listOf("katachi: domain.Service, api.Handler — allowed by class HealthService (ServiceRole.kt:80)"), marks.map { it.tooltip })
    }
}
