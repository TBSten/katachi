package me.tbsten.katachi.script.internal

import java.nio.file.Path
import kotlin.io.path.writeText

/** The Kotest class of a spec style, the part after `kotest-` in `--test-framework kotest-free`: `free` is `FreeSpec`. */
internal fun kotestSpecClass(style: String): String = style.replaceFirstChar(Char::uppercaseChar) + "Spec"

/**
 * ProjectArchitectureTest.kt. The test name is English whatever the language (a Japanese one breaks Gradle's report under a
 * POSIX locale). With konsist it passes
 * FileConstraintCheck() (an experimental API), without which ktFileContent { } and the like are not
 * evaluated. No maxViolations: `-Dkatachi.maxViolations=all` shows them all. The kit's `write_test_kt`.
 * A Kotest test is written in [kotestStyle] (KATACHI-301).
 */
internal fun ScriptContext.writeTestKt(file: Path, pkg: String, konsist: Boolean, testFramework: String, kotestStyle: String) {
    val testName = Messages.ScaffoldGradleEdits.PROJECT_MATCHES_DECLARATION_TEST_NAME
    val assertion = if (konsist) "projectArchitecture.assert(FileConstraintCheck())" else "projectArchitecture.assert()"
    val katachiImports = if (konsist) {
        "import me.tbsten.katachi.ExperimentalKatachiApi\nimport me.tbsten.katachi.check.FileConstraintCheck\nimport me.tbsten.katachi.check.assert\n"
    } else {
        "import me.tbsten.katachi.check.assert\n"
    }
    val text = if (testFramework == "kotest") {
        val specClass = kotestSpecClass(kotestStyle)
        val optIn = if (konsist) "@file:OptIn(ExperimentalKatachiApi::class)\n\n" else ""
        "${optIn}package $pkg.test.architecture\n\nimport io.kotest.core.spec.style.$specClass\n$katachiImports\n" +
            kotestSpecBody(kotestStyle, specClass, testName, assertion)
    } else {
        val optIn = if (konsist) "    @OptIn(ExperimentalKatachiApi::class)\n" else ""
        "package $pkg.test.architecture\n\n${katachiImports}import org.junit.jupiter.api.Test\n\n" +
            "class ProjectArchitectureTest {\n$optIn    @Test\n    fun `$testName`() {\n        $assertion\n    }\n}\n"
    }
    file.writeText(text)
}

/** The class of ProjectArchitectureTest.kt in a Kotest [style], running [assertion] in a test named [testName]. */
private fun kotestSpecBody(style: String, specClass: String, testName: String, assertion: String): String {
    if (style == "annotation") {
        return "class ProjectArchitectureTest : $specClass() {\n    @Test\n    fun `$testName`() {\n        $assertion\n    }\n}\n"
    }
    // The styles that need a container around the test name it after the object the test checks.
    val container = "\"ProjectArchitecture\""
    val test = "\"$testName\""
    val blocks = when (style) {
        "string", "free" -> listOf(test)
        "should" -> listOf("should($test)")
        "describe" -> listOf("describe($container)", "it($test)")
        "behavior" -> listOf("Given($container)", "Then($test)")
        "word" -> listOf("$container should", test)
        "feature" -> listOf("feature($container)", "scenario($test)")
        "expect" -> listOf("context($container)", "expect($test)")
        else -> listOf("test($test)")
    }
    return "class ProjectArchitectureTest : $specClass({\n${nestBlocks(blocks, assertion, depth = 1)}})\n"
}

/** [blocks] opened one inside another (`describe(...) {`, then `it(...) {`), with [body] in the innermost. */
private fun nestBlocks(blocks: List<String>, body: String, depth: Int): String {
    val indent = "    ".repeat(depth)
    val block = blocks.firstOrNull() ?: return "$indent$body\n"
    return "$indent$block {\n${nestBlocks(blocks.drop(1), body, depth + 1)}$indent}\n"
}
