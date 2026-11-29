package me.tbsten.katachi.test.architecture.architectureutil

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.tbsten.katachi.processor.ArchitectureDeclarationContext
import me.tbsten.katachi.processor.ArchitectureProcessNoArgContext
import me.tbsten.katachi.processor.ArchitectureProcessorNoArg

/**
 * Reads the diff report's JSON and writes whether the pull request needs a human review.
 *
 * ```sh
 * ./gradlew :architecture-test:katachiDiff
 * ./gradlew :architecture-test:katachiAutoMerge
 * ```
 *
 * Arguments (`--arg key=value`):
 * - `diffJson` ... the report, default `build/katachi/diff/diff-report.json`
 * - `output` ... the verdict, default `build/katachi/auto-merge/verdict.json`
 * - `allow` ... components that need no review, comma separated enum names, default `Docs,CiAndDevSupport`
 *
 * The verdict is `{ "shouldReview": Boolean, "reasons": [...], "impactComponents": [...] }`. The run
 * itself passes either way: a pull request that needs a review is an answer, not a failure.
 */
object AutoMergeJudge : ArchitectureProcessorNoArg<ReviewVerdict> {
    private const val DEFAULT_DIFF_JSON = "build/katachi/diff/diff-report.json"
    private const val DEFAULT_OUTPUT = "build/katachi/auto-merge/verdict.json"

    override fun process(context: ArchitectureProcessNoArgContext): Result<ReviewVerdict> = runCatching {
        val args = context.rawArgs
        val summary = readDiffSummary(File(args["diffJson"] ?: DEFAULT_DIFF_JSON).readText())
        val allowed = args["allow"]?.let(::parseAllowedComponents) ?: DefaultAutoMergeComponents

        val verdict = judgeReview(summary, context.architecture, allowed)

        val output = File(args["output"] ?: DEFAULT_OUTPUT)
        output.absoluteFile.parentFile?.mkdirs()
        output.writeText(verdictJson(verdict))
        context.log(
            if (verdict.shouldReview) "Review needed: ${verdict.reasons.joinToString("; ")}" else "No review needed",
        )
        verdict
    }

    override fun undeclaredArgNames(context: ArchitectureDeclarationContext): Set<String> =
        setOf("diffJson", "output", "allow")
}

fun readDiffSummary(json: String): DiffSummary {
    val summary = Json.parseToJsonElement(json).jsonObject.getValue("summary").jsonObject
    fun count(key: String) = summary[key]?.jsonPrimitive?.int ?: 0
    return DiffSummary(
        changedRoles = summary.getValue("changedRoles").jsonArray.map { it.jsonPrimitive.content },
        noRoleFileCount = count("noRoleFileCount"),
        noRoleDeletedFileCount = count("noRoleDeletedFileCount"),
        ignoredFileCount = count("ignoredFileCount"),
    )
}

fun parseAllowedComponents(text: String): Set<ScopeOfImpactComponent> =
    text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { name ->
        requireNotNull(ScopeOfImpactComponent.entries.firstOrNull { it.name == name }) {
            "allow=$name は ScopeOfImpactComponent に無い。${ScopeOfImpactComponent.entries.joinToString { it.name }} のどれか"
        }
    }.toSet()

fun verdictJson(verdict: ReviewVerdict): String {
    val json: JsonObject = buildJsonObject {
        put("shouldReview", verdict.shouldReview)
        put("reasons", JsonArray(verdict.reasons.map(::JsonPrimitive)))
        put("impactComponents", JsonArray(verdict.impactComponents.map { JsonPrimitive(it.name) }))
    }
    return Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), json) + "\n"
}
