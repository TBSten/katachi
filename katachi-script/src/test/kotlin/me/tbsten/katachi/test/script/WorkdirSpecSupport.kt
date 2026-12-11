package me.tbsten.katachi.test.script

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.readText
import kotlin.io.path.writeText

// Projects with working directories, worktrees and a recorded Gradle, for the Workdir*Spec.

/**
 * A repository whose main work tree holds the working directory (recording [projectDir] of it as the
 * project root), and a linked worktree of it laid out as `git worktree add` leaves it.
 */
internal class WorktreeFixture(projectDir: String = "", definitionInMain: Boolean = true) {
    val main: Path = createTempDirectory("katachi-main-")
    val worktree: Path = createTempDirectory("katachi-worktree-")
    private val mainProject = main.resolve(projectDir).normalize()
    val workdir: Path = main.resolve(".local/install-katachi")

    init {
        main.resolve(".git/worktrees/wt").createDirectories()
        main.resolve(".git/worktrees/wt/commondir").writeText("../..\n")
        worktree.resolve(".git").writeText("gitdir: ${main.resolve(".git/worktrees/wt")}\n")

        workdir.resolve("tmp").createDirectories()
        workdir.resolve("check-list.html").writeText(checkListHtml("""{"meta": {"projectRoot": "$mainProject"}, "steps": []}""", "ja"))

        definitionProject(mainProject, withDefinition = definitionInMain)
        definitionProject(worktree.resolve(projectDir).normalize(), withDefinition = true)
    }

    fun env(): Map<String, String> = mapOf("PATH" to System.getenv("PATH"), "KATACHI_WORKDIR" to workdir.toString())

    fun runFromWorktree(vararg args: String): RecordedRun = runWithDefinition(worktree, args.toList(), env())
}

/** [runCapturing] with a Gradle that answers with the one Role [definitionProject] writes, into the project root it is asked to run in. */
internal fun runWithDefinition(cwd: Path, args: List<String>, env: Map<String, String> = emptyMap()): RecordedRun = runCapturing(
    cwd,
    args,
    env,
    gradle = FakeGradle(json = definitionJson(roles = listOf(roleJson("Mixed", "MixedRole.kt", layout = listOf(layoutFile("README.md"), layoutFile("LICENSE")))))),
)

internal fun definitionProject(dir: Path, withDefinition: Boolean) {
    dir.createDirectories()
    if (withDefinition) {
        dir.resolve("gradlew").writeText("")
        val definition = dir.resolve("architecture-test/src/test/kotlin").createDirectories()
        // lint names the definition directory it read only when it reports something, so give it one finding.
        definition.resolve("MixedRole.kt").writeText("val m = \"Mixed\".role { layout { \"README.md\".file(); \"LICENSE\".file() } }\n")
    }
}

/**
 * [dir] as a project with a definition, with the working directory in `.local/install-katachi` recording
 * [recordedRoot] as `meta.projectRoot` (and [recordedWorkdir] as `meta.workdir`), as `cp -r` leaves a copy. Returns the
 * working directory.
 */
internal fun projectRecording(dir: Path, recordedRoot: Path, recordedWorkdir: String? = null, withDefinition: Boolean = true): Path {
    definitionProject(dir, withDefinition)
    val workdir = dir.resolve(".local/install-katachi")
    workdir.resolve("tmp").createDirectories()
    val meta = listOfNotNull("\"projectRoot\": \"$recordedRoot\"", recordedWorkdir?.let { "\"workdir\": \"$it\"" }).joinToString(", ")
    workdir.resolve("check-list.html").writeText(checkListHtml("""{"meta": {$meta}, "steps": []}""", "ja"))
    return workdir
}

internal fun git(dir: Path, vararg args: String) {
    val command = listOf("git", "-c", "user.name=katachi", "-c", "user.email=katachi@example.com", "-c", "commit.gpgsign=false") + args
    val process = ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().readText()
    check(process.waitFor() == 0) { "git ${args.joinToString(" ")} failed: $output" }
}

/** A project holding a new working directory and an old one left from an earlier setup. */
internal fun projectWithTwoWorkdirs(lang: String? = null): Path {
    val project = projectWithWorkdir("""{"meta": {"moduleDir": "static-analysis/katachi"}, "steps": []}""", lang ?: "ja")
    val old = project.resolve(".local/install-katachi-old")
    old.resolve("tmp").createDirectories()
    old.resolve("check-list.html").writeText(checkListHtml("""{"meta": {}, "steps": []}""", lang ?: "en"))
    definitionProject(project, withDefinition = false)
    project.resolve("static-analysis/katachi/src/test/kotlin").createDirectories()
    project.resolve("gradlew").writeText("")
    return project
}
