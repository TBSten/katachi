package me.tbsten.katachi.test.architecture.processor.reviewlevel

import java.io.File
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import me.tbsten.katachi.dsl.Group
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.processor.ArchitectureProcessContext
import me.tbsten.katachi.processor.ArchitectureProcessor

/**
 * Judges the [ReviewLevel] a pull request of this repository needs, for the `review-level-label`
 * workflow to label it `レビュー:不要` or `レビュー:必要` (KATACHI-518). It only answers: it neither
 * approves nor merges.
 *
 * It reads the JSON that `katachiDiff` wrote for the same change rather than comparing again, and
 * answers [ReviewLevel.Required] when any of these holds: a changed file belongs to no role, a
 * deleted file belonged to no role, no role changed, or a changed role is at [ReviewLevel.Required].
 * A changed file under a directory that `ignore()` leaves out counts for the role that wrote the
 * `ignore()`; one no role ignores needs a review on its own.
 *
 * Only this repository uses it, through `:architecture-test:katachiReviewLevel`: katachi does not
 * ship it as a built-in processor.
 */
object ReviewLevelJudge : ArchitectureProcessor<ReviewLevelJudge.Args, ReviewLevelJudge.Verdict> {
    override val argsSerializer: KSerializer<Args> = Args.serializer()

    override fun process(context: ArchitectureProcessContext<Args>): Result<Verdict> = runCatching {
        val reportFile = File(context.args.diffReport)
        require(reportFile.isFile) {
            "No diff report at ${reportFile.absolutePath}. Run `./gradlew :architecture-test:katachiDiff` with the same range first."
        }
        val report = Json.parseToJsonElement(reportFile.readText()).jsonObject
        val summary = report.getValue("summary").jsonObject
        val rolesByName = context.roles.associateBy { it.qualifiedName }
        val changedRoles = summary.getValue("changedRoles").jsonArray.map { name ->
            val qualifiedName = name.jsonPrimitive.content
            requireNotNull(rolesByName[qualifiedName]) { "The diff report names a role the definition does not have: $qualifiedName" }
        }
        val ignoreEntries = context.declaredEntries.filter { it.kind == LayoutEntryKind.Ignore }
        val ignoringRolesByFile = report.filesOf("ignored").map { path ->
            ignoreEntries.filter { it.path.coversFile(path) }.map { it.role }.distinct()
        }
        val verdict = judge(
            changedRoles = changedRoles,
            ignoringRoles = ignoringRolesByFile.flatten(),
            noRoleFileCount = summary.getValue("noRoleFileCount").jsonPrimitive.int,
            noRoleDeletedFileCount = summary.getValue("noRoleDeletedFileCount").jsonPrimitive.int,
            unownedIgnoredFileCount = ignoringRolesByFile.count { it.isEmpty() },
            allGroups = context.groups.flatMap { it.selfAndDescendants() },
        )
        val output = File(context.args.outputFile)
        output.absoluteFile.parentFile.mkdirs()
        output.writeText(verdict.toJson())
        context.log("Review level: ${verdict.level.name}" + verdict.reasons.joinToString("") { "\n- $it" })
        context.log("Wrote ${output.absolutePath}")
        verdict
    }

    /** Each settable as `--arg <name>=<value>`. */
    @Serializable
    data class Args(
        /** The JSON `katachiDiff` wrote for the change, relative to the directory the processor was started in. */
        val diffReport: String = "build/katachi/diff/diff-report.json",
        /** Where the verdict's JSON (`level`, `changedRoles`, `reasons`) goes. */
        val outputFile: String = "build/katachi/reviewLevel/verdict.json",
    )

    /** What [ReviewLevelJudge] answered for one change. [reasons] says why a review is needed, empty at [ReviewLevel.Skip]. */
    data class Verdict(val level: ReviewLevel, val changedRoles: List<String>, val reasons: List<String>) {
        fun toJson(): String = buildJsonObject {
            put("level", level.name)
            putJsonArray("changedRoles") { changedRoles.forEach { add(JsonPrimitive(it)) } }
            putJsonArray("reasons") { reasons.forEach { add(JsonPrimitive(it)) } }
        }.toString()
    }
}

/** Every reason found is listed, not only the first. */
internal fun judge(
    changedRoles: List<Role>,
    ignoringRoles: List<Role>,
    noRoleFileCount: Int,
    noRoleDeletedFileCount: Int,
    unownedIgnoredFileCount: Int,
    allGroups: List<Group>,
): ReviewLevelJudge.Verdict {
    val touched = (changedRoles + ignoringRoles).distinct()
    val reasons = buildList {
        if (noRoleFileCount > 0) add("$noRoleFileCount changed file(s) belong to no role.")
        if (noRoleDeletedFileCount > 0) add("$noRoleDeletedFileCount deleted file(s) belonged to no role.")
        if (unownedIgnoredFileCount > 0) add("$unownedIgnoredFileCount changed file(s) are under an ignored directory no role owns.")
        if (touched.isEmpty()) add("No role changed.")
        touched.filter { reviewLevelOf(it, allGroups) == ReviewLevel.Required }
            .forEach { add("${it.qualifiedName} is at review level Required.") }
    }
    return ReviewLevelJudge.Verdict(
        level = if (reasons.isEmpty()) ReviewLevel.Skip else ReviewLevel.Required,
        changedRoles = touched.map { it.qualifiedName },
        reasons = reasons,
    )
}

private fun JsonObject.filesOf(key: String): List<String> =
    getValue(key).jsonObject.getValue("files").jsonArray.map { it.jsonObject.getValue("path").jsonPrimitive.content }

private fun Group.selfAndDescendants(): List<Group> = listOf(this) + groups.flatMap { it.selfAndDescendants() }

// Whether a file lies below the directory an `ignore()` entry names; `*` stops at `/`, `**` does not.
private fun String.coversFile(file: String): Boolean {
    val pattern = split("**").joinToString(".*") { part -> part.split("*").joinToString("[^/]*") { Regex.escape(it) } }
    return Regex("$pattern/.+").matches(file)
}
