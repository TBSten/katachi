package me.tbsten.katachi.test.resolve

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.repositoryOf

/** Which roles `ResolveRole` answers for a path, and what it says when there is none. */
class ResolveRoleSpec : FreeSpec({
    "ファイル" - {
        "layout が許す Role と、合致した行を答える" {
            val resolved = featureArchitecture.resolve("feature/home/ui/home/HomeCard.kt")
            resolved.isDirectory shouldBe false
            resolved.roleNames() shouldBe listOf("Feature.Ui")
            resolved.matches.single().path shouldBe "feature/*/ui/*/*.kt"
            resolved.matches.single().declaredAt.fileName shouldBe "ResolveRoleSpecSupport.kt"
        }

        "複数の Role が許すなら、全部を宣言順に答える" {
            featureArchitecture.resolve("feature/home/ui/home/HomeScreen.kt").roleNames() shouldBe
                listOf("Feature.Screen", "Feature.Ui")
        }

        "ファイルが無くても、定義だけで答える" {
            val empty = repositoryOf { }
            featureArchitecture.resolve("feature/settings/ui/settings/SettingsScreen.kt", empty).roleNames() shouldBe
                listOf("Feature.Screen", "Feature.Ui")
        }

        "anyFile() のディレクトリ直下のファイルは、その行で答える" {
            val resolved = featureArchitecture.resolve("feature/home/docs/overview.md")
            resolved.roleNames() shouldBe listOf("Feature.Docs")
            resolved.matches.single().kind shouldBe LayoutEntryKind.AnyFile
        }

        "ルート直下のファイルも答える" {
            featureArchitecture.resolve("README.md").roleNames() shouldBe listOf("Root")
        }

        "検査が各 Role に数えるファイルと、答えが食い違わない" {
            val byFile = featureArchitecture.process(featureRepository) { context ->
                context.roles.flatMap { role -> context.filesOf(role).map { it to role.qualifiedName } }
                    .groupBy({ it.first }, { it.second })
            }
            byFile.keys.shouldNotBeEmpty()
            for ((file, roles) in byFile) featureArchitecture.resolve(file).roleNames().sorted() shouldBe roles.sorted()
        }
    }

    "Role が無いファイル" - {
        "どの Role も許さなければ 0 件で、近い場所を添える" {
            val resolved = featureArchitecture.resolve("feature/home/ui/home/detail/DetailScreen.kt")
            resolved.roles.shouldBeEmpty()
            resolved.ignoredBy shouldBe null
            resolved.captureMismatch shouldBe null
            resolved.nearby.map { "${it.role.qualifiedName} ${it.directory} ${it.filePattern}" } shouldBe listOf(
                "Feature.Screen feature/home/ui/home *Screen.kt",
                "Feature.Ui feature/home/ui/home *.kt",
                "Feature.Docs feature/home/docs null",
            )
        }

        "ignore() の下なら、ignore した行を添える" {
            val resolved = featureArchitecture.resolve("build/classes/Home.class")
            resolved.roles.shouldBeEmpty()
            val ignoredBy = resolved.ignoredBy.shouldNotBeNull()
            ignoredBy.role.qualifiedName shouldBe "Root"
            ignoredBy.path shouldBe "build"
            resolved.nearby.shouldBeEmpty()
        }

        "パターンは合うが capture が食い違うなら、食い違いと正しい置き場所を添える" {
            val resolved = screenOnlyArchitecture.resolve("feature/home/ui/settings/HomeScreen.kt")
            resolved.roles.shouldBeEmpty()
            val mismatch = resolved.captureMismatch.shouldNotBeNull()
            mismatch.role.qualifiedName shouldBe "Feature.Screen"
            mismatch.expectedPath shouldBe "feature/home/ui/home/HomeScreen.kt"
            resolved.nearby.shouldBeEmpty()
        }

        "capture が食い違っても、別の Role が許すならその Role を答える" {
            val resolved = featureArchitecture.resolve("feature/home/ui/settings/HomeScreen.kt")
            resolved.roleNames() shouldBe listOf("Feature.Ui")
            resolved.captureMismatch shouldBe null
        }
    }

    "ディレクトリ" - {
        "末尾が / なら、その下に何かを宣言している Role を宣言順に答える" {
            val resolved = featureArchitecture.resolve("feature/settings/ui/")
            resolved.isDirectory shouldBe true
            resolved.path shouldBe "feature/settings/ui"
            resolved.roleNames() shouldBe listOf("Feature.Screen", "Feature.Ui")
        }

        "実在するディレクトリは / が無くてもディレクトリとして答える" {
            val resolved = featureArchitecture.resolve("feature")
            resolved.isDirectory shouldBe true
            resolved.roleNames() shouldBe listOf("Feature.Screen", "Feature.Ui", "Feature.Docs")
        }

        "ディレクトリには、途中のディレクトリの行ではなく、そこに何を置くかの行を添える" {
            featureArchitecture.resolve("feature").matches.map { "${it.kind} ${it.path}" } shouldBe listOf(
                "File feature/*/ui/*/*Screen.kt",
                "File feature/*/ui/*/*.kt",
                "AnyFile feature/*/docs",
            )
        }

        "実在せず / も無いパスはファイルとして読む" {
            val resolved = featureArchitecture.resolve("feature/settings/ui")
            resolved.isDirectory shouldBe false
            resolved.roles.shouldBeEmpty()
        }

        "何も宣言されていないディレクトリは 0 件" {
            val resolved = featureArchitecture.resolve("tools")
            resolved.isDirectory shouldBe true
            resolved.roles.shouldBeEmpty()
            resolved.ignoredBy shouldBe null
        }

        "ignore() したディレクトリとその下は、ignore した行を添える" {
            featureArchitecture.resolve("build").ignoredBy.shouldNotBeNull().path shouldBe "build"
            featureArchitecture.resolve("build/classes/").ignoredBy.shouldNotBeNull().path shouldBe "build"
        }

        "プロジェクトルートは、layout を持つ全部の Role を答える" {
            val resolved = featureArchitecture.resolve(".")
            resolved.isDirectory shouldBe true
            resolved.path shouldBe "."
            resolved.roleNames() shouldBe listOf("Root", "Feature.Screen", "Feature.Ui", "Feature.Docs")
        }

        "ignore() の行は、ディレクトリに何かを宣言した行に数えない" {
            val architecture = architectureOf {
                "Gradle".role {
                    layout {
                        "build".ignore()
                        "build.gradle.kts".file()
                    }
                }
                "Cache".role { layout { ".cache".ignore() } }
            }
            architecture.resolve(".").matches.map { "${it.role.qualifiedName} ${it.path}" } shouldBe
                listOf("Gradle build.gradle.kts")
        }
    }
})
