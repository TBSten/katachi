package me.tbsten.katachi.intellij.data

import me.tbsten.katachi.intellij.model.ConstraintBackend
import me.tbsten.katachi.intellij.model.DefinitionModel
import me.tbsten.katachi.intellij.testing.DefinitionFixtures
import java.nio.file.Path
import java.nio.file.Paths

abstract class RealDefinitionContractTestBase {
    internal class Sample(
        val name: String,
        val roles: Int,
        val groups: Int,
        val constraints: Int,
        /** Constraints that wrote `fileDeclarations`, and the files they explain (a file once per constraint). */
        val explainedFiles: Int,
        val declarations: Int,
        val allowedByAnythingElse: Int,
        /** Tracked files no role holds (an `UnexpectedFile`, a file in an `UnexpectedDirectory`, or a `CaptureMismatch`) that the sample's `katachi-baseline.json` holds back on purpose, in `git ls-files` order. */
        val heldBack: List<String> = emptyList(),
        /** Declarations (`<file> <name>`) a `ktFileContent { }` rejects that the sample's `katachi-baseline.json` holds back on purpose. */
        val rejectedDeclarations: List<String> = emptyList(),
    ) {
        val fixture: String get() = "real-$name-definition"
        val definition: DefinitionModel get() = DefinitionFixtures.definition(fixture)

        /** The checkout's copy of the sample the fixture was taken from. */
        val directory: Path get() = Paths.get("../sample/$name").toAbsolutePath().normalize()
    }

    internal val samples = listOf(
        Sample(
            "jvm", roles = 30, groups = 8, constraints = 6, explainedFiles = 7, declarations = 7, allowedByAnythingElse = 0,
            heldBack = listOf(
                "src/main/kotlin/com/example/controller/health/LegacyStatusController.kt",
                "src/main/kotlin/com/example/service/LegacyHealthCheck.kt",
            ),
            rejectedDeclarations = listOf("src/main/kotlin/com/example/service/LegacyStatusService.kt LegacyStatusService"),
        ),
        Sample("android", roles = 37, groups = 8, constraints = 10, explainedFiles = 15, declarations = 28, allowedByAnythingElse = 0,
            heldBack = listOf(
                "data/src/main/kotlin/com/example/sample/data/legacy/LegacyUserCache.kt",
                "feature/home/src/main/kotlin/com/example/sample/feature/home/HomeFormatter.kt",
            ),
        ),
        Sample("kmp", roles = 44, groups = 8, constraints = 8, explainedFiles = 10, declarations = 14, allowedByAnythingElse = 3,
            heldBack = listOf("data/src/androidMain/kotlin/com/example/kmp/data/user/UserAgent.android.kt"),
        ),
    )

    internal val ktFileContentConstraints = { definition: DefinitionModel ->
        definition.roles.flatMap { role -> role.constraints.filter { it.backend == ConstraintBackend.KtFileContent }.map { role to it } }
    }

    /** `git ls-files` of [directory] (relative to it), or `null` when git or the repository is not there. */
    internal fun gitTrackedFilesOf(directory: Path): List<String>? = try {
        val process = ProcessBuilder("git", "ls-files", "-z").directory(directory.toFile()).redirectErrorStream(false).start()
        val output = process.inputStream.readBytes().toString(Charsets.UTF_8)
        if (process.waitFor() == 0) output.split('\u0000').filter { it.isNotEmpty() } else null
    } catch (_: java.io.IOException) {
        null
    }
}
