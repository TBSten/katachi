package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.kotlin.ktsFile

class LayoutFlatteningSpec : FreeSpec({
    "キーの種類" - {
        "layout 直下のファイルはリポジトリルート直下のパスになる" {
            layoutOf {
                ".gitignore".file()
            }.shape() shouldBe listOf(".gitignore [File] required")
        }

        "ディレクトリの入れ子はルートからの相対パスに展開される" {
            layoutOf {
                "gradle" { "libs.versions.toml".file() }
            }.shape() shouldBe listOf(
                "gradle [Directory]",
                "gradle/libs.versions.toml [File] required",
            )
        }

        "複数階層のキーは1階層ずつのディレクトリに展開される" {
            layoutOf {
                "app/ios" { ignore() }
            }.shape() shouldBe listOf(
                "app [Directory]",
                "app/ios [Ignore]",
            )
        }

        "複数階層のファイルキーは途中がディレクトリ・末尾だけがファイルになる" {
            layoutOf {
                "gradle/libs.versions.toml".file()
            }.shape() shouldBe listOf(
                "gradle [Directory]",
                "gradle/libs.versions.toml [File] required",
            )
        }

        "空のディレクトリブロックはディレクトリ1件だけに展開される" {
            layoutOf {
                "di" { }
            }.shape() shouldBe listOf("di [Directory]")
        }
    }

    "ファイル指定" - {
        "file は名前をそのまま使う" {
            layoutOf { "libs.versions.toml".file() }.shape() shouldBe
                listOf("libs.versions.toml [File] required")
        }

        "ktFile は .kt を付ける" {
            layoutOf { "GetUserUseCase".ktFile() }.shape() shouldBe
                listOf("GetUserUseCase.kt [File] required")
        }

        "ktsFile は .kts を付ける" {
            layoutOf { "build.gradle".ktsFile() }.shape() shouldBe
                listOf("build.gradle.kts [File] required")
        }
    }

    "anyFile と ignore" - {
        "anyFile はディレクトリを AnyFile 種別にする" {
            layoutOf {
                "generated" { anyFile() }
            }.shape() shouldBe listOf("generated [AnyFile]")
        }

        "anyFile を書いたディレクトリにも明示のファイルを並べられる" {
            layoutOf {
                "generated" {
                    anyFile()
                    "README.md".file()
                }
            }.shape() shouldBe listOf(
                "generated [AnyFile]",
                "generated/README.md [File] required",
            )
        }

        "ブロック内の ignore とパスに対する ignore は同じ結果になる" {
            val inBlock = layoutOf { "build" { ignore() } }
            val onPath = layoutOf { "build".ignore() }

            inBlock.shape() shouldBe listOf("build [Ignore]")
            onPath.shape() shouldBe inBlock.shape()
        }

        "ignore は anyFile より強い" {
            layoutOf {
                "legacy" {
                    anyFile()
                    ignore()
                }
            }.shape() shouldBe listOf("legacy [Ignore]")
        }

        "ignore されたディレクトリは Missing の対象にならない" {
            layoutOf { "build".ignore() }.single().required shouldBe false
        }
    }

    "存在（required / optional）" - {
        "ワイルドカードを含まないファイルは必須になる" {
            layoutOf { "gradle/libs.versions.toml".file() }
                .single { it.kind == LayoutEntryKind.File }
                .required shouldBe true
        }

        "ワイルドカードを含むファイルは自動で optional になる" {
            layoutOf { "*UseCase".ktFile() }.single().required shouldBe false
        }

        "optional を付けたファイルは必須でなくなる" {
            layoutOf { "CHANGELOG.md".file().optional() }.single().required shouldBe false
        }

        "親ディレクトリのワイルドカードもファイルを optional にする" {
            layoutOf {
                "feature" / "*" / "README.md".file()
            }.single { it.kind == LayoutEntryKind.File }.required shouldBe false
        }

        "ディレクトリは必須にならない" {
            layoutOf {
                "gradle" { "libs.versions.toml".file() }
            }.single { it.kind == LayoutEntryKind.Directory }.required shouldBe false
        }

        "anyFile のディレクトリも必須にならない" {
            layoutOf { "generated" { anyFile() } }.single().required shouldBe false
        }
    }

    "description" - {
        "ディレクトリブロックの description が展開結果に載る" {
            layoutOf {
                "core/domain" {
                    description = "複数 feature から使われるもの"
                    "*UseCase".ktFile()
                }
            }.shape() shouldBe listOf(
                "core [Directory]",
                "core/domain [Directory] \"複数 feature から使われるもの\"",
                "core/domain/*UseCase.kt [File]",
            )
        }
    }
})
