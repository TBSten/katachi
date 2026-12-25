package me.tbsten.katachi.test.resolve

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.processor.internal.runProcessors
import me.tbsten.katachi.resolve.ResolveRole

/** The text `katachiResolveRole` prints -- pinned so a change to it is deliberate. */
class ResolveRoleTextSpec : FreeSpec({
    val screenSite = siteOf(featureArchitecture, "feature/home/ui/home/HomeScreen.kt", "Feature.Screen")
    val uiSite = siteOf(featureArchitecture, "feature/home/ui/home/HomeScreen.kt", "Feature.Ui")
    val docsSite = siteOf(featureArchitecture, "feature/home/docs/a.md", "Feature.Docs")

    "パスが 1 つなら Roles(n): と Role ごとの行だけを出す" {
        featureArchitecture.resolveAll("feature/home/ui/home/HomeScreen.kt").toString() shouldBe """
            Roles(2):
              Feature.Screen
                Pattern: feature/*/ui/*/*Screen.kt
                Declared at: $screenSite
              Feature.Ui
                Pattern: feature/*/ui/*/*.kt
                Declared at: $uiSite
        """.trimIndent()
    }

    "anyFile() の行はディレクトリとして書く" {
        featureArchitecture.resolveAll("feature/home/docs/a.md").toString() shouldBe """
            Roles(1):
              Feature.Docs
                Pattern: feature/*/docs/ (anyFile())
                Declared at: $docsSite
        """.trimIndent()
    }

    "Role が無いファイルは、近い場所を file:// で出す" {
        featureArchitecture.resolveAll("feature/home/ui/home/detail/DetailScreen.kt").toString() shouldBe """
            Roles(0):
              No role is defined for this file.
              Nearby locations:
                Feature.Screen file:///repo/feature/home/ui/home/ (*Screen.kt)
                Feature.Ui     file:///repo/feature/home/ui/home/ (*.kt)
                Feature.Docs   file:///repo/feature/home/docs/
        """.trimIndent()
    }

    "近い場所も無ければ 1 行だけ" {
        featureArchitecture.resolveAll("LICENSE").toString() shouldBe """
            Roles(0):
              No role is defined for this file.
        """.trimIndent()
    }

    "ignore() の下は、ignore した行を出す" {
        val ignoreSite = featureArchitecture.resolve("build/").ignoredBy?.declaredAt
        featureArchitecture.resolveAll("build/classes/Home.class").toString() shouldBe """
            Roles(0):
              Ignored: the layout of role Root leaves it out, so the check does not look at it.
                Pattern: build/ (ignore())
                Declared at: $ignoreSite
        """.trimIndent()
    }

    "capture の食い違いは、食い違った名前と正しい置き場所を出す" {
        val site = screenOnlyArchitecture.resolve("feature/home/ui/home/HomeScreen.kt").matches.single().declaredAt
        screenOnlyArchitecture.resolveAll("feature/home/ui/settings/HomeScreen.kt").toString() shouldBe """
            Roles(0):
              No role allows this file: it matches a pattern of role Feature.Screen, but the levels named by capture("feature") do not agree.
                Pattern: feature/${'$'}{feature}/ui/${'$'}{feature}/*Screen.kt
                Declared at: $site
                Expected path: file:///repo/feature/home/ui/home/HomeScreen.kt
        """.trimIndent()
    }

    "何も宣言されていないディレクトリはそう言う" {
        featureArchitecture.resolveAll("tools/").toString() shouldBe """
            Roles(0):
              No role declares anything in this directory.
        """.trimIndent()
    }

    "パスが複数なら、パスの行を前に置いて空行で区切る" {
        featureArchitecture.resolveAll("README.md", "tools/", "LICENSE").toString() shouldBe """
            file:///repo/README.md
            Roles(1):
              Root
                Pattern: README.md
                Declared at: ${siteOf(featureArchitecture, "README.md", "Root")}

            file:///repo/tools/
            Roles(0):
              No role declares anything in this directory.

            file:///repo/LICENSE
            Roles(0):
              No role is defined for this file.
        """.trimIndent()
    }

    "processor として走らせると、[OK] の直後に答えがそのまま出る" {
        val lines = mutableListOf<String>()
        val summary = runProcessors(
            architecture = featureArchitecture,
            registry = mapOf("resolveRole" to ResolveRole::class.java),
            processorKeys = listOf("resolveRole"),
            rawArgs = mapOf("path" to "feature/home/ui/home/HomeCard.kt"),
            fileSystem = featureRepository,
            out = lines::add,
        )
        summary.failed shouldBe 0
        lines.joinToString("\n") shouldContain """
            [OK] resolveRole
            Roles(1):
              Feature.Ui
                Pattern: feature/*/ui/*/*.kt
                Declared at: $uiSite
        """.trimIndent()
    }

    "Role が 0 件でも processor は成功で終わる" {
        val lines = mutableListOf<String>()
        val summary = runProcessors(
            architecture = featureArchitecture,
            registry = mapOf("resolveRole" to ResolveRole::class.java),
            processorKeys = listOf("resolveRole"),
            rawArgs = mapOf("path" to "LICENSE"),
            fileSystem = featureRepository,
            out = lines::add,
        )
        summary.failed shouldBe 0
        lines.joinToString("\n") shouldContain "[OK] resolveRole\nRoles(0):\n  No role is defined for this file."
    }
})
