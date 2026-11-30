package me.tbsten.katachi.test.docs

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

/**
 * What the root `README.md` says: the index of the whole output, and a section per group.
 *
 * Every page here is compared in full rather than searched for a substring. The root page is the
 * one a reader arrives at knowing nothing, so what is *not* on it matters as much as what is, and
 * only a whole-page comparison says both.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class RootPageSpec : FreeSpec({
    "ページ全体" - {
        "索引が先、group ごとの節が後ろに並ぶ" {
            val arch = architecture {
                title = "myapp"
                description = "このリポジトリの構成。"
                "Changelog".role { }
                "api".group {
                    title = "API"
                    "Controller".role { summary = "HTTP のリクエストを1つ受け取る" }
                    "KtorPlugin".role { summary = "Ktor の Application への横断的な設定" }
                }
                "domain".group {
                    title = "ドメイン"
                    "Service".role { summary = "アプリ固有の振る舞い" }
                }
            }

            arch.rootReadme() shouldBe
                """
                # myapp documentation

                このリポジトリの構成。

                ## Document map

                - [Changelog](./Changelog.md)

                ### [API](./api/README.md)

                - [Controller](./api/Controller.md)
                - [KtorPlugin](./api/KtorPlugin.md)

                ### [ドメイン](./domain/README.md)

                - [Service](./domain/Service.md)

                ## Roles at the root

                - [Changelog](./Changelog.md)

                ## API

                - [Controller](./api/Controller.md) ... HTTP のリクエストを1つ受け取る
                - [KtorPlugin](./api/KtorPlugin.md) ... Ktor の Application への横断的な設定

                ## ドメイン

                - [Service](./domain/Service.md) ... アプリ固有の振る舞い
                """.trimIndent() + "\n"
        }

        "何も宣言していなければ見出しだけになる" {
            withClue("中身の無い ## Document map は、見出しが無いより読み手に伝えるものが少ない") {
                architecture { }.rootReadme() shouldBe "# Architecture documentation\n"
            }
        }
    }
})
