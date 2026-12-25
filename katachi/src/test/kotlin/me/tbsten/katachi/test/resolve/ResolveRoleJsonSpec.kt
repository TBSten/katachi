package me.tbsten.katachi.test.resolve

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.nio.file.Files
import me.tbsten.katachi.internal.fileUri
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.processor.internal.runProcessors
import me.tbsten.katachi.resolve.KatachiResolveRoleIoException
import me.tbsten.katachi.resolve.ResolveRole
import me.tbsten.katachi.resolve.ResolveRoleFormat

/** The JSON `katachiResolveRole --arg format=json` writes -- pinned so a change to it is deliberate. */
class ResolveRoleJsonSpec : FreeSpec({
    val screenSite = siteOf(featureArchitecture, "feature/home/ui/home/HomeScreen.kt", "Feature.Screen")
    val uiSite = siteOf(featureArchitecture, "feature/home/ui/home/HomeScreen.kt", "Feature.Ui")

    "format=json は答えをファイルに書き、text も同じように答える" {
        val directory = Files.createTempDirectory("katachi-resolve-role").toFile()
        try {
            val output = directory.resolve("nested/roles.json")
            val logged = mutableListOf<String>()
            val summary = runProcessors(
                architecture = featureArchitecture,
                registry = mapOf("resolveRole" to ResolveRole::class.java),
                processorKeys = listOf("resolveRole"),
                rawArgs = mapOf(
                    "path" to "feature/home/ui/home/HomeScreen.kt,build/classes/Home.class,feature/home/ui/home/detail/DetailScreen.kt",
                    "format" to "json",
                    "output" to output.path,
                ),
                fileSystem = featureRepository,
                out = logged::add,
            )
            summary.failed shouldBe 0
            logged shouldContain "  [resolveRole] Wrote ${fileUri(output.absolutePath)} "
            logged.joinToString("\n") shouldContain "Roles(2):\n  Feature.Screen"
            val ignoreSite = featureArchitecture.resolve("build/").ignoredBy?.declaredAt
            output.readText() shouldBe """
                {
                  "schemaVersion": 1,
                  "projectRoot": "/repo",
                  "paths": [
                    {
                      "path": "feature/home/ui/home/HomeScreen.kt",
                      "kind": "file",
                      "roles": [
                        {
                          "role": "Feature.Screen",
                          "name": "Screen",
                          "groupPath": ["Feature"],
                          "title": "Screen",
                          "summary": "A screen of one feature",
                          "matchedBy": {
                            "pattern": "feature/*/ui/*/*Screen.kt",
                            "kind": "file",
                            "declaredAt": "$screenSite"
                          }
                        },
                        {
                          "role": "Feature.Ui",
                          "name": "Ui",
                          "groupPath": ["Feature"],
                          "title": null,
                          "summary": null,
                          "matchedBy": {
                            "pattern": "feature/*/ui/*/*.kt",
                            "kind": "file",
                            "declaredAt": "$uiSite"
                          }
                        }
                      ],
                      "ignoredBy": null,
                      "captureMismatch": null,
                      "nearby": []
                    },
                    {
                      "path": "build/classes/Home.class",
                      "kind": "file",
                      "roles": [],
                      "ignoredBy": {
                        "role": "Root",
                        "pattern": "build",
                        "declaredAt": "$ignoreSite"
                      },
                      "captureMismatch": null,
                      "nearby": []
                    },
                    {
                      "path": "feature/home/ui/home/detail/DetailScreen.kt",
                      "kind": "file",
                      "roles": [],
                      "ignoredBy": null,
                      "captureMismatch": null,
                      "nearby": [
                        {
                          "role": "Feature.Screen",
                          "directory": "feature/home/ui/home",
                          "filePattern": "*Screen.kt"
                        },
                        {
                          "role": "Feature.Ui",
                          "directory": "feature/home/ui/home",
                          "filePattern": "*.kt"
                        },
                        {
                          "role": "Feature.Docs",
                          "directory": "feature/home/docs",
                          "filePattern": null
                        }
                      ]
                    }
                  ]
                }

            """.trimIndent()
        } finally {
            directory.deleteRecursively()
        }
    }

    "capture の食い違いとディレクトリも JSON に入る" {
        val directory = Files.createTempDirectory("katachi-resolve-role").toFile()
        try {
            val output = directory.resolve("roles.json")
            screenOnlyArchitecture.process(
                ResolveRole,
                ResolveRole.Args(
                    path = listOf("feature/home/ui/settings/HomeScreen.kt", "feature/"),
                    format = ResolveRoleFormat.Json,
                    output = output.path,
                ),
                featureRepository,
            ).getOrThrow()
            val json = output.readText()
            json shouldContain "\"expectedPath\": \"feature/home/ui/home/HomeScreen.kt\""
            json shouldContain "\"pattern\": \"feature/${'$'}{feature}/ui/${'$'}{feature}/*Screen.kt\""
            json shouldContain "\"kind\": \"directory\""
        } finally {
            directory.deleteRecursively()
        }
    }

    "text のときはファイルを書かない" {
        val directory = Files.createTempDirectory("katachi-resolve-role").toFile()
        try {
            val output = directory.resolve("roles.json")
            featureArchitecture.process(
                ResolveRole,
                ResolveRole.Args(path = listOf("README.md"), output = output.path),
                featureRepository,
            ).getOrThrow()
            output.exists() shouldBe false
        } finally {
            directory.deleteRecursively()
        }
    }

    "書けないときは、書こうとした場所を伝えて失敗にする" {
        val directory = Files.createTempDirectory("katachi-resolve-role").toFile()
        try {
            // A directory where the file should go: refused on every OS, and for root too.
            val output = directory.resolve("roles.json").also { it.mkdirs() }
            val failure = shouldThrow<KatachiResolveRoleIoException> {
                featureArchitecture.process(
                    ResolveRole,
                    ResolveRole.Args(path = listOf("README.md"), format = ResolveRoleFormat.Json, output = output.path),
                    featureRepository,
                ).getOrThrow()
            }
            failure.output shouldBe output.path
            failure.message shouldContain "Cannot write the resolved roles to ${fileUri(output.absolutePath)} ."
            failure.message shouldContain "--arg output="
        } finally {
            directory.deleteRecursively()
        }
    }
})
