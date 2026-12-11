package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.title

/** The root page passes the link check. */
class RootPageLinkCheckSpec : FreeSpec({
    "リンク切れ検査を1件も鳴らさない" {
        val arch = architecture {
            "Changelog".role { }
            "a".group { "b".group { "c".group { "d".group { "e".group { "Deep".role { } } } } } }
            "domain".group {
                title = "ドメイン"
                "UseCase".role { }
                "model".group { "Entity".role { } }
            }
        }

        withClue("ルートが書くリンクが1つでも実在しないページを指していれば documents() が落ちる") {
            arch.documents().keys.toList() shouldContainExactly listOf(
                "README.md",
                "Changelog.md",
                "a/README.md",
                "a/b/README.md",
                "a/b/c/README.md",
                "a/b/c/d/README.md",
                "a/b/c/d/e/README.md",
                "a/b/c/d/e/Deep.md",
                "domain/README.md",
                "domain/UseCase.md",
                "domain/model/README.md",
                "domain/model/Entity.md",
            )
        }
    }
})
