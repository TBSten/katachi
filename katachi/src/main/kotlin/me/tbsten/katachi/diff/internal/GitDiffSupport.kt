package me.tbsten.katachi.diff.internal

import me.tbsten.katachi.dsl.files.internal.withGitWorkTree
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import me.tbsten.katachi.dsl.files.FsPath

internal const val BINARY_SNIFF_BYTES: Int = 8000

internal val GITHUB_REMOTE: Regex = Regex("""github\.com[:/]([^/]+)/([^/]+?)(?:\.git)?/?$""")

internal class CommandResult(val exitCode: Int, val stdout: String, val stderr: String)

internal fun run(root: FsPath, command: List<String>): CommandResult {
    // stderr goes to a file rather than a pipe: two undrained pipes can deadlock the child.
    val stderrFile = File.createTempFile("katachi-diff", ".stderr")
    try {
        val process = try {
            ProcessBuilder(command)
                .withGitWorkTree()
                .directory(File(root.value))
                .redirectError(stderrFile)
                .start()
        } catch (cause: IOException) {
            return CommandResult(exitCode = -1, stdout = "", stderr = cause.message.orEmpty())
        }
        val stdout = process.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
        if (!process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return CommandResult(exitCode = -1, stdout = stdout, stderr = "Timed out after $COMMAND_TIMEOUT_SECONDS seconds.")
        }
        return CommandResult(process.exitValue(), stdout, stderrFile.readText().trim())
    } finally {
        stderrFile.delete()
    }
}

internal const val COMMAND_TIMEOUT_SECONDS: Long = 120L
