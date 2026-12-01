package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.Title
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.processor.process
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/**
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.dsl` にしてはいけない。
 * 宣言位置の捕捉が katachi 自身のフレームとして読み飛ばしてしまう（DeclarationSiteSpec 参照）。
 */
class RootRoleSpec : FreeSpec({
    "宣言" - {
        "architecture { } の直下に役割を宣言でき、allRoles に入る" {
            val arch = architecture {
                "UseCase".role { }
            }

            arch.allRoles.map { it.name } shouldContainExactly listOf("UseCase")
        }

        "ルート直下の役割の qualifiedName は役割名そのもので、groupPath は空になる" {
            val arch = architecture {
                "UseCase".role { }
            }

            val role = arch.allRoles.single()
            role.qualifiedName shouldBe "UseCase"
            role.groupPath.shouldBeEmpty()
        }

        "ルート直下の役割と group 直下の役割を混ぜて宣言できる" {
            val arch = architecture {
                "Readme".role { }
                "domain".group {
                    "UseCase".role { }
                    "model".group { "Entity".role { } }
                }
                "Gitignore".role { }
            }

            arch.roles.map { it.name } shouldContainExactly listOf("Readme", "Gitignore")
            arch.groups.map { it.name } shouldContainExactly listOf("domain")
            arch.allRoles.map { it.qualifiedName } shouldContainExactly
                listOf("Readme", "Gitignore", "domain.UseCase", "domain.model.Entity")
        }

        "group を1つも持たない定義でも役割を宣言できる" {
            val arch = architecture {
                "Readme".role { }
            }

            arch.groups.shouldBeEmpty()
            arch.allRoles.single().qualifiedName shouldBe "Readme"
        }

        "ルート直下の役割も group 内と同じプロパティを書ける" {
            val arch = architecture {
                "Readme".role { title = "README" }
            }

            arch.allRoles.single()[Title] shouldBe "README"
        }

        "ルート直下の役割の宣言位置はそれを書いた行を指す" {
            val arch = architecture {
                "Readme".role { }
            }

            // この行番号はファイル内の位置に依存する。上のブロックを動かしたら直すこと。
            arch.allRoles.single().declaredAt.fileName shouldBe "RootRoleSpec.kt"
            arch.allRoles.single().declaredAt.lineNumber shouldBe 74
        }
    }

    "layout" - {
        "ルート直下の役割の layout { } が平坦化される" {
            val arch = architecture {
                "Gitignore".role { layout { ".gitignore".file() } }
            }

            arch.flattenLayout().map { it.path } shouldContainExactly listOf(".gitignore")
        }

        "ルート直下の役割の layout は group 内の役割の layout と並んで平坦化される" {
            val arch = architecture {
                "Gitignore".role { layout { ".gitignore".file() } }
                "domain".group {
                    "UseCase".role { layout { "useCase" { } } }
                }
            }

            arch.flattenLayout().map { it.role.qualifiedName to it.path } shouldContainExactly
                listOf("Gitignore" to ".gitignore", "domain.UseCase" to "useCase")
        }

        "processor のモデルからもルート直下の役割とそのエントリが見える" {
            val arch = architecture {
                "Gitignore".role { layout { ".gitignore".file() } }
            }

            // 宣言しか読まないので、ファイルシステムに触ったら落ちるものを渡してよい。
            arch.process(ForbiddenFileSystem) { model ->
                model.roles.map { it.qualifiedName } + model.declaredEntries.map { it.path }
            } shouldContainExactly listOf("Gitignore", ".gitignore")
        }
    }
})
