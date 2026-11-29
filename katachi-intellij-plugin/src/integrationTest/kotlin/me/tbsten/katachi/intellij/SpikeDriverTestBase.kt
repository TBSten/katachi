package me.tbsten.katachi.intellij

import com.intellij.driver.client.Remote
import com.intellij.driver.sdk.waitFor
import com.intellij.ide.starter.di.di
import com.intellij.ide.starter.path.GlobalPaths
import com.intellij.ide.starter.runner.Starter
import org.kodein.di.DI
import org.kodein.di.bindSingleton
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.TimeUnit

abstract class SpikeDriverTestBase {
    internal val sample: Path = Paths.get(System.getProperty("katachi.smoke.sampleProject"))

    internal val ideHome: Path = Paths.get(System.getProperty("katachi.smoke.ideHome"))

    internal val workDir: Path = Paths.get(System.getProperty("katachi.smoke.workDir")).resolve("spike-driver")

    internal data class SpikeDriverResult(val visibleBeforeOpen: Boolean, val visibleAfterOpen: Boolean, val newSubmenuItems: List<String>)

    /**
     * Starter puts its IDE copies, configs and logs under `<git root>/out/ide-tests` by default,
     * which here is the katachi repository itself; move them under [directory].
     */
    internal fun keepStarterFilesUnder(directory: Path) {
        Files.createDirectories(directory)
        di = DI {
            extend(di)
            bindSingleton<GlobalPaths>(overrides = true) { object : GlobalPaths(directory) {} }
        }
    }

    /**
     * The IDE the build resolved is the `Contents` of a macOS bundle, and Starter only accepts a
     * `.app` directory, so the bundle is rebuilt around a copy of it. A copy and not a symbolic
     * link: macOS kills (exit 137) a signed launcher whose bundle is a link to elsewhere.
     */
    internal fun appBundleOf(contents: Path): Path {
        val bundle = workDir.resolve("ide/${SmokeProduct.appName}")
        if (!Files.exists(bundle.resolve("Contents/Info.plist"))) {
            run(workDir, "rm", "-rf", bundle.toString())
            Files.createDirectories(bundle)
            run(workDir, "ditto", contents.toString(), bundle.resolve("Contents").toString())
        }
        return bundle
    }

    /**
     * sample/jvm includes the whole repository (`includeBuild("../..")`), so the repository is
     * copied without build output, and sample/jvm inside the copy is what the IDE opens. `git init`
     * keeps katachi's `gitTracked()` working in the copy. Returns the root of the copy.
     */
    internal fun copyOfSample(): Path {
        val repository = sample.resolve("../..").normalize()
        // A fresh directory each run: Finder writes .DS_Store back into a copy while it is deleted, so `rm -rf` of a fixed path fails.
        Files.createDirectories(workDir)
        Files.newDirectoryStream(workDir, "repository*").use { entries -> entries.forEach { it.toFile().deleteRecursively() } }
        val destination = Files.createTempDirectory(workDir, "repository-")
        run(workDir, "rsync", "-a", *REPOSITORY_COPY_EXCLUDES, "$repository/", "$destination/")
        run(destination, "git", "init", "-q")
        return destination
    }

    internal fun run(directory: Path, vararg command: String) {
        Files.createDirectories(directory)
        val process = ProcessBuilder(*command).directory(directory.toFile()).inheritIO().start()
        check(
            process.waitFor(5, TimeUnit.MINUTES) &&
                    process.exitValue() == 0
        ) { "${command.joinToString(" ")} failed" }
    }
}

/** [me.tbsten.katachi.intellij.ide.debug.KatachiDebugBridge], seen from Driver (a copy of [KatachiDebugBridgeRef]: S3 only reads it). */
@Remote("me.tbsten.katachi.intellij.ide.debug.KatachiDebugBridge", plugin = "me.tbsten.katachi.intellij")
interface SpikeDebugBridgeRef {
    fun describeState(): String
}
