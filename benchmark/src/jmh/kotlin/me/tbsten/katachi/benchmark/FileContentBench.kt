package me.tbsten.katachi.benchmark

import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.FileSelection
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.json.jsonFile
import me.tbsten.katachi.dsl.markdown.markdownFile
import me.tbsten.katachi.dsl.xml.xmlFile
import me.tbsten.katachi.dsl.yaml.yamlFile
import me.tbsten.katachi.json.jsonFileContent
import me.tbsten.katachi.markdown.markdownFileContent
import me.tbsten.katachi.xml.xmlFileContent
import me.tbsten.katachi.yaml.yamlFileContent
import org.openjdk.jmh.annotations.Benchmark
import org.openjdk.jmh.annotations.BenchmarkMode
import org.openjdk.jmh.annotations.Fork
import org.openjdk.jmh.annotations.Measurement
import org.openjdk.jmh.annotations.Mode
import org.openjdk.jmh.annotations.OutputTimeUnit
import org.openjdk.jmh.annotations.Param
import org.openjdk.jmh.annotations.Scope
import org.openjdk.jmh.annotations.Setup
import org.openjdk.jmh.annotations.State
import org.openjdk.jmh.annotations.TearDown
import org.openjdk.jmh.annotations.Warmup

/**
 * The whole check of a project of JSON, YAML, XML and Markdown files, one role per format with
 * its `jsonFileContent { }`, `yamlFileContent { }`, `xmlFileContent { }` or
 * `markdownFileContent { }`, warm: what reading each file once and walking its tree adds to a run.
 *
 * Every file holds the same few lines (an id, a name, a short list), so the cost grows with the
 * number of files, not with their size. `files` is the number of files of each format: the
 * project has four times as many.
 *
 * ## Example 1: run only this benchmark, briefly
 * ```sh
 * ./gradlew :benchmark:jmh -Pjmh.includes=FileContentBench -Pjmh.quick=true
 * ```
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Fork(2)
@Warmup(iterations = 3, time = 2)
@Measurement(iterations = 5, time = 2)
open class FileContentBench {
    @Param("50", "500")
    @JvmField
    var files: Int = 0

    private lateinit var directory: File
    private lateinit var architecture: Architecture
    private lateinit var fileSystem: RealFileSystem

    @Setup
    fun setUp() {
        directory = Files.createTempDirectory("katachi-benchmark-content-").toFile()
        write(".git/HEAD", "ref: refs/heads/main\n")
        repeat(files) { index ->
            write("data/json/$index.json", """{ "id": $index, "name": "item $index", "tags": ["a", "b"] }""")
            write("data/yaml/$index.yaml", "id: $index\nname: item $index\ntags:\n  - a\n  - b\n")
            write("data/xml/$index.xml", """<item id="$index"><name>item $index</name></item>""")
            write("data/markdown/$index.md", "# Item $index\n\n## Notes\n\nSome text.\n")
        }
        architecture = contentArchitecture()
        fileSystem = RealFileSystem(directory.absoluteFile)
        check(architecture.validate(fileSystem, FileConstraintCheck()).isEmpty()) {
            "the generated files are meant to hold for every block"
        }
    }

    @TearDown
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Benchmark
    fun validateWithFileContent(): List<Violation> = architecture.validate(fileSystem, FileConstraintCheck())

    private fun write(path: String, text: String) {
        val file = File(directory, path)
        file.parentFile.mkdirs()
        file.writeText(text)
    }
}

private fun contentArchitecture(): Architecture = architecture {
    files = FileSelection.WholeTree
    "content".group {
        "Json".role {
            layout { "data/json" { "*".jsonFile() } }
            jsonFileContent {
                required("id") { number() }
                required("name") { string() }
                allow("tags") { array { items { string() } } }
            }
        }
        "Yaml".role {
            layout { "data/yaml" { "*".yamlFile() } }
            yamlFileContent {
                required("id") { number() }
                required("name") { string() }
                allow("tags") { array { items { string() } } }
            }
        }
        "Xml".role {
            layout { "data/xml" { "*".xmlFile() } }
            xmlFileContent {
                required("item") {
                    requiredAttribute("id")
                    requiredElement("name") { anythingInside() }
                }
            }
        }
        "Markdown".role {
            layout { "data/markdown" { "*".markdownFile() } }
            markdownFileContent {
                requiredHeading(1) {
                    allowHeading(2, "*")
                    anythingInside()
                }
            }
        }
    }
}
