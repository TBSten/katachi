package me.tbsten.katachi.test.processor

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.random.Random
import me.tbsten.katachi.test.ide.rootlessProject
import me.tbsten.katachi.test.template.withTempProject

private const val OLD_TIME: Long = 1_000_000_000_000L

/** The operations DefinitionErrorsMain performs. */
class DefinitionErrorsOperationsSpec : FreeSpec({
    "操作の列" - {
        val variants: List<Variant> = listOf(
            Variant("正しい", ValidEntryPoint::class, ::validProject, errors = emptyList(), writesDefinition = true, walkFailed = false),
            Variant("初期化の誤り", DuplicateGroupEntryPoint::class, ::validProject, errors = listOf("entryPoint"), writesDefinition = false),
            Variant("平坦化の誤り", WildcardTemplateEntryPoint::class, ::validProject, errors = listOf("processor"), writesDefinition = false),
            Variant("templateSet の初期化の誤り", ReadOutsideMemberEntryPoint::class, ::validProject, errors = listOf("entryPoint"), writesDefinition = false),
            Variant("templateSet の平坦化の誤り", UnknownMemberEntryPoint::class, ::validProject, errors = listOf("processor"), writesDefinition = false),
            Variant("環境の誤り", ValidEntryPoint::class, ::rootlessProject, errors = emptyList(), writesDefinition = true, walkFailed = true),
        )

        "変種を 1〜8 個並べて順に走らせても、definition.json は最後に書いた実行のもの、誤りは最後の実行のもの" {
            val random = Random(20261017)
            repeat(40) { round ->
                val sequence = List(random.nextInt(1, 9)) { variants.random(random) }
                withTempProject { root ->
                    var lastDefinition: String? = null
                    var lastWalkFailed = false
                    sequence.forEachIndexed { step, variant ->
                        // An old time stamp, so that a run that writes is told from one that leaves the file alone.
                        File(root, "definition.json").takeIf { it.exists() }?.setLastModified(OLD_TIME)
                        val run = runDefinitionMain(variant.entryPoint, variant.project(), root)
                        val label = "round $round step $step ${variant.name} of ${sequence.map { it.name }}"

                        run.errors.readText().let { json ->
                            Regex("\"phase\": \"(\\w+)\"").findAll(json).map { it.groupValues[1] }.toList()
                                .also { phases -> (label to phases) shouldBe (label to variant.errors) }
                        }
                        if (variant.writesDefinition) {
                            lastDefinition = run.definition.readText()
                            lastWalkFailed = variant.walkFailed
                            (label to (run.definition.lastModified() > OLD_TIME)) shouldBe (label to true)
                        } else if (run.definition.exists()) {
                            (label to run.definition.lastModified()) shouldBe (label to OLD_TIME)
                        }
                        (label to run.definition.exists()) shouldBe (label to (lastDefinition != null))
                        if (lastDefinition != null) {
                            val now = run.definition.readText()
                            (label to now) shouldBe (label to lastDefinition)
                            (label to now.contains("\"kind\": \"WalkFailed\"")) shouldBe (label to lastWalkFailed)
                        }
                        (run.status == 0) shouldBe variant.errors.isEmpty()
                    }
                }
            }
        }
    }
})
