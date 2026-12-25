package me.tbsten.katachi.test.resolve

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.processor.decodeFromStringMap
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.resolve.KatachiResolveRoleNoPathException
import me.tbsten.katachi.resolve.KatachiResolveRolePathOutsideProjectException
import me.tbsten.katachi.resolve.ResolveRole
import me.tbsten.katachi.resolve.ResolveRoleFormat
import me.tbsten.katachi.test.check.repositoryOf

/** How `ResolveRole` reads the paths it is given: what they are relative to, and which it refuses. */
class ResolveRolePathSpec : FreeSpec({
    val expected = "feature/home/ui/home/HomeCard.kt"

    "パスの読み方" - {
        "相対パスはプロジェクトルートから読む（作業ディレクトリからではない）" {
            val inModule = repositoryOf(workingDirectory = "/repo/architecture-test") { }
            featureArchitecture.resolve(expected, inModule).roleNames() shouldBe listOf("Feature.Ui")
        }

        "ルートの下の絶対パスは、ルートからの相対に直す" {
            featureArchitecture.resolve("/repo/$expected").path shouldBe expected
        }

        "file:// の URI も受ける" {
            featureArchitecture.resolve("file:///repo/$expected").path shouldBe expected
            featureArchitecture.resolve("file:///repo/feature/home/docs/My%20Notes.md").path shouldBe
                "feature/home/docs/My Notes.md"
        }

        "./ と .. と \\ と重なった / を畳む" {
            featureArchitecture.resolve("./feature/settings/../home//ui/home/HomeCard.kt").path shouldBe expected
            featureArchitecture.resolve("feature\\home\\ui\\home\\HomeCard.kt").path shouldBe expected
        }

        "glob の文字はただの文字として読む" {
            val resolved = featureArchitecture.resolve("feature/*/ui/*/*.kt")
            resolved.path shouldBe "feature/*/ui/*/*.kt"
            resolved.roleNames() shouldBe listOf("Feature.Ui")
        }

        "複数のパスは、渡した順に答える" {
            val resolved = featureArchitecture.resolveAll("README.md", expected, "build/")
            resolved.paths.map { it.path } shouldBe listOf("README.md", expected, "build")
            resolved.projectRoot shouldBe "/repo"
        }
    }

    "失敗にするパス" - {
        "ルートより上へ出る相対パスは、ルートの外として失敗にする" {
            val failure = shouldThrow<KatachiResolveRolePathOutsideProjectException> {
                featureArchitecture.resolve("feature/../../other/Main.kt")
            }
            failure.path shouldBe "feature/../../other/Main.kt"
            failure.projectRoot shouldBe "/repo"
            failure.message shouldBe """
                --arg path=feature/../../other/Main.kt is outside the project root file:///repo .
                Roles are declared for the paths under the project root, so no layout { } can allow it.
                Pass a path relative to the project root, or an absolute path under it.
            """.trimIndent()
        }

        "ルートの外の絶対パスも失敗にする" {
            shouldThrow<KatachiResolveRolePathOutsideProjectException> { featureArchitecture.resolve("/elsewhere/Main.kt") }
            shouldThrow<KatachiResolveRolePathOutsideProjectException> { featureArchitecture.resolve("/repository/Main.kt") }
        }

        "パスが 1 つも無ければ、渡し方を伝えて失敗にする" {
            val failure = shouldThrow<KatachiResolveRoleNoPathException> { featureArchitecture.resolveAll() }
            failure.message shouldContain "--arg path=<path>"
            shouldThrow<KatachiResolveRoleNoPathException> { featureArchitecture.resolveAll("", " ") }
        }

        "失敗は process の外へ投げず、failure で返す" {
            val result = featureArchitecture.process(ResolveRole, ResolveRole.Args(path = listOf("../x")), featureRepository)
            result.isFailure shouldBe true
        }
    }

    "--arg からの読み取り" - {
        "path はカンマで複数に分かれ、format は小文字で読む" {
            decodeFromStringMap(
                ResolveRole.Args.serializer(),
                mapOf("path" to "README.md,feature/home/", "format" to "json", "output" to "out/roles.json"),
            ) shouldBe ResolveRole.Args(
                path = listOf("README.md", "feature/home/"),
                format = ResolveRoleFormat.Json,
                output = "out/roles.json",
            )
        }

        "path だけなら text で、JSON の書き出し先は build の下" {
            decodeFromStringMap(ResolveRole.Args.serializer(), mapOf("path" to "README.md")) shouldBe
                ResolveRole.Args(
                    path = listOf("README.md"),
                    format = ResolveRoleFormat.Text,
                    output = "build/katachi/resolveRole/resolved-roles.json",
                )
        }
    }
})
