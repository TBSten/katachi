package me.tbsten.katachi.test.docs

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.docs.internal.referenceOf
import me.tbsten.katachi.docs.internal.roleReferenceJson
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/**
 * The one JSON file of `format = Json`: which keys it has, that they are always there, and that
 * two runs write the same bytes.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */
class DocumentationJsonSpec : FreeSpec({
    "形" - {
        "schemaVersion が先頭にある" {
            architecture { }.json() shouldContain "\"schemaVersion\": 1"
            architecture { }.json().lines()[1].trim() shouldBe "\"schemaVersion\": 1,"
        }

        "空の定義でもキーは全部あり、値が無ければ null" {
            architecture { }.json() shouldBe """
                {
                  "schemaVersion": 1,
                  "title": "Architecture",
                  "summary": null,
                  "description": null,
                  "groups": [],
                  "roles": []
                }
            """.trimIndent() + "\n"
        }

        "役割は名前・要約・説明・属する group を持つ" {
            val arch = architecture {
                title = "myapp"
                "domain".group {
                    "UseCase".role {
                        summary = "1つの振る舞い"
                        description = "詳しい説明。"
                        example("GetUserUseCase", "ユーザーを取得する")
                    }
                }
            }

            val json = arch.json()
            json shouldContain "\"title\": \"myapp\""
            json shouldContain "\"qualifiedName\": \"domain.UseCase\""
            json shouldContain "\"summary\": \"1つの振る舞い\""
            json shouldContain "\"group\": \"domain\""
            json shouldContain "\"name\": \"GetUserUseCase\""
            json shouldContain "\"description\": \"ユーザーを取得する\""
        }

        "group に属さない役割の group は null" {
            architecture { "Changelog".role { } }.json() shouldContain "\"group\": null"
        }

        "ネストした group は parent で親を指す" {
            val arch = architecture {
                "domain".group { "model".group { "Entity".role { } } }
            }

            arch.json() shouldContain "\"parent\": \"domain\""
            arch.json() shouldContain "\"parent\": null"
        }

        "配置は placements に入る" {
            val arch = architecture {
                "Script".role { layout { "scripts" / "*.sh".file() } }
            }

            arch.json() shouldContain "\"path\": \"scripts/*.sh\""
        }
    }

    "documented = false" - {
        "外した役割も group も出ない" {
            val arch = architecture {
                "Internal".role { documented = false }
                "build".group {
                    documented = false
                    "Output".role { }
                }
                "Public".role { }
            }

            val json = arch.json()
            json shouldContain "\"name\": \"Public\""
            json shouldNotContain "Internal"
            json shouldNotContain "Output"
            json shouldNotContain "\"name\": \"build\""
        }
    }

    "書き出し" - {
        "文字列はエスケープされる" {
            val arch = architecture { "Quote".role { summary = "a \"b\"\\c\nd\te" } }

            arch.json() shouldContain "\"summary\": \"a \\\"b\\\"\\\\c\\nd\\te\""
        }

        "制御文字は \\u 形式になる" {
            val arch = architecture { "Bell".role { summary = "a\u0007b" } }

            arch.json() shouldContain "a\\u0007b"
        }

        "2回書いても同じバイト列で、末尾は改行 1 つ" {
            val arch = architecture {
                "domain".group { "UseCase".role { summary = "x" } }
            }

            arch.json() shouldBe arch.json()
            arch.json() shouldEndWith "}\n"
        }
    }
})

private fun Architecture.json(): String = process(ForbiddenFileSystem) { context ->
    roleReferenceJson(referenceOf(context))
}
