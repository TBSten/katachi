package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.title

/** The heading the tree is written under, which is also how a spec asks whether it is there. */
private const val TREE_HEADING: String = "## Placement in this group"

/** The tree of one page, without its heading and fence — which is what the specs above compare. */
private fun Architecture.tree(path: String, heading: String = TREE_HEADING): String {
    val page = page(path)
    val opening = "$heading\n\n```\n"
    withClue("配置のツリーが無い:\n$page") { page shouldContain opening }
    return page.substringAfter(opening).substringBefore("\n```")
}

/** Building the directory tree never reads the file system. */
class DirectoryTreeNoIoSpec : FreeSpec({
    "ツリーの組み立てはファイルシステムを1度も読まない" {
        val arch = architecture {
            "feature".group {
                "Screen".role {
                    title = "画面"
                    layout { "feature/*" { mainSourceSet / kotlin / "*Screen".ktFile() } }
                }
            }
        }

        withClue("読んだら ForbiddenFileSystem が投げる。実在するディレクトリを数えに行っていない証拠でもある") {
            arch.tree("feature/README.md") shouldContain "feature/*"
        }
    }
})
