package me.tbsten.katachi.test.diff

import com.networknt.schema.Schema
import com.networknt.schema.SchemaRegistry
import com.networknt.schema.SpecificationVersion
import java.io.File
import java.nio.file.Files
import me.tbsten.katachi.diff.diffWeight
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.processor.internal.process

val schema = diffReportSchema()

val arch = architecture {
    files = wholeTree()
    "Presentation".group {
        title = "画面"
        "ViewModel".role {
            diffWeight = 2.0
            layout { "app" / "**" / "*ViewModel.kt".file() }
        }
        "Screen".role { layout { "app" / "**" / "*Screen.kt".file() } }
    }
    "Root".role {
        layout {
            "gradlew".file()
            ".gitignore".file()
            "generated".ignore()
        }
    }
}

private fun diffReportSchema(): Schema {
    val text = checkNotNull(DiffReportDataSpec::class.java.classLoader.getResourceAsStream("diff/diff-report.schema.json")) {
        "diff/diff-report.schema.json is missing from the test resources"
    }.use { it.readBytes().toString(Charsets.UTF_8) }
    return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7).getSchema(text)
}

internal class DataRepository(val dir: File) {
    fun write(path: String, content: String) {
        dir.resolve(path).apply { parentFile.mkdirs() }.writeText(content)
    }

    fun commit(message: String) {
        git("add", "-A")
        git("-c", "user.name=t", "-c", "user.email=t@example.com", "commit", "-q", "--allow-empty", "-m", message)
    }

    fun git(vararg args: String): String {
        val process = ProcessBuilder(listOf("git", *args)).directory(dir).redirectErrorStream(true).start()
        val output = process.inputStream.readBytes().toString(Charsets.UTF_8)
        if (process.waitFor() != 0) throw IllegalStateException("git ${args.joinToString(" ")} failed: $output")
        return output
    }
}

internal inline fun withDataRepository(block: (DataRepository) -> Unit) {
    val dir = Files.createTempDirectory("katachi-diff-data").toFile()
    try {
        val repo = DataRepository(dir)
        repo.git("init", "-q")
        repo.write("gradlew", "")
        repo.write(".gitignore", "out/\n")
        block(repo)
    } finally {
        dir.deleteRecursively()
    }
}
