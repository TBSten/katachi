package me.tbsten.katachi.test.processor

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.processor.KatachiUnknownRoleException
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.processor.process
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.layoutArchitecture
import me.tbsten.katachi.test.check.repositoryOf
import me.tbsten.katachi.test.dsl.files.FileSystemTouchedException
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

class ArchitectureProcessContextSpec : FreeSpec({
    "ファイルシステムに触る境界" - {
        "宣言しか見ない processor はファイルシステムに触らない" {
            val definition = architectureOf {
                "domain".group {
                    "UseCase".role { layout { "useCase" / "*UseCase".ktFile() } }
                }
            }

            definition.process(ForbiddenFileSystem) { context ->
                context.groups.map { it.qualifiedName } +
                    context.roles.map { it.qualifiedName } +
                    context.declaredEntries.map { it.path }
            } shouldBe listOf("domain", "domain.UseCase", "useCase", "useCase/*UseCase.kt")
        }

        "filesOf を呼んだときに初めてファイルシステムに触る" {
            val definition = layoutArchitecture { "useCase" / "*UseCase".ktFile() }

            shouldThrow<FileSystemTouchedException> {
                definition.process(ForbiddenFileSystem) { context ->
                    context.filesOf(context.roles.single())
                }
            }
        }

        "filesOf を何度呼んでも走査は1度だけ行われる" {
            val definition = layoutArchitecture { "core" / "*.kt".file() }
            // Counted rather than asserted against a fixed number: what matters is that the
            // second and third call cost nothing, not how many directories one walk lists.
            fun listCallsWhenCalled(times: Int): Int {
                val tree = CountingFileSystem(repositoryOf { "core" { "App.kt"(); "Main.kt"() } })
                definition.process(tree) { context ->
                    val role = context.roles.single()
                    repeat(times) { context.filesOf(role) }
                }
                return tree.listCalls
            }

            listCallsWhenCalled(times = 3) shouldBe listCallsWhenCalled(times = 1)
        }
    }

    "filesOf" - {
        "glob が重なるファイルは一致した役割すべてで返る" {
            val definition = architectureOf {
                "domain".group {
                    "UseCase".role { layout { "core" / "*.kt".file() } }
                    "Api".role { layout { "core" / "*Api.kt".file() } }
                }
            }

            definition.process(repositoryOf { "core" { "GetUser.kt"(); "UserApi.kt"() } }) { context ->
                context.roles.associate { it.qualifiedName to context.filesOf(it) }
            } shouldBe mapOf(
                "domain.UseCase" to listOf("core/GetUser.kt", "core/UserApi.kt"),
                "domain.Api" to listOf("core/UserApi.kt"),
            )
        }

        "同じ役割が2つの宣言で同じファイルに一致しても1度だけ返る" {
            val definition = layoutArchitecture {
                "core" / "*.kt".file()
                "core" / "App.kt".file()
            }

            definition.process(repositoryOf { "core" { "App.kt"() } }) { context ->
                context.filesOf(context.roles.single())
            } shouldBe listOf("core/App.kt")
        }

        "anyFile を宣言した役割には直下のファイルが入る" {
            val definition = layoutArchitecture { "generated" { anyFile() } }

            definition.process(repositoryOf { "generated" { "a.kt"(); "b.txt"() } }) { context ->
                context.filesOf(context.roles.single())
            } shouldBe listOf("generated/a.kt", "generated/b.txt")
        }

        "実体の無い宣言しか持たない役割は空になる" {
            val definition = layoutArchitecture { "gradle" / "libs.versions.toml".file() }

            definition.process(repositoryOf { }) { context ->
                context.filesOf(context.roles.single())
            } shouldBe emptyList()
        }

        "ignore した配下のファイルは返らない" {
            val definition = layoutArchitecture { "build".ignore() }

            definition.process(repositoryOf { "build" { "output.jar"() } }) { context ->
                context.filesOf(context.roles.single())
            } shouldBe emptyList()
        }

        "宣言のないファイルはどの役割にも入らない" {
            val definition = layoutArchitecture { "core" / "App.kt".file() }

            definition.process(repositoryOf { "core" { "App.kt"(); "notes.md"() } }) { context ->
                context.filesOf(context.roles.single())
            } shouldBe listOf("core/App.kt")
        }
    }

    "別の定義の役割" - {
        // filesByRole は Role を同一性で引く。別の Architecture 由来の Role は永遠に
        // 一致しないので、素通しすると「この役割は何も持っていない」と区別が付かない
        // 空リストが返る。architecture { } を val ではなく fun で包めば毎回起きる。
        "filesOf に渡すと落ちる" {
            val definition = layoutArchitecture { "core" / "App.kt".file() }
            val another = layoutArchitecture { "core" / "App.kt".file() }

            val thrown = shouldThrow<KatachiUnknownRoleException> {
                definition.process(repositoryOf { "core" { "App.kt"() } }) { context ->
                    context.filesOf(another.allRoles.single())
                }
            }

            thrown.role.qualifiedName shouldBe "app.Role"
        }

        "落ちる前にファイルシステムには触らない" {
            val definition = layoutArchitecture { "core" / "App.kt".file() }
            val another = layoutArchitecture { "core" / "App.kt".file() }

            shouldThrow<KatachiUnknownRoleException> {
                definition.process(ForbiddenFileSystem) { context ->
                    context.filesOf(another.allRoles.single())
                }
            }
        }

        "メッセージは役割の qualifiedName と宣言位置を名指しする" {
            val definition = layoutArchitecture { "core" / "App.kt".file() }
            val another = layoutArchitecture { "core" / "App.kt".file() }

            val thrown = shouldThrow<KatachiUnknownRoleException> {
                definition.process(ForbiddenFileSystem) { context ->
                    context.filesOf(another.allRoles.single())
                }
            }

            // 例外が公開している値と文面が食い違わないことの固定。宣言位置は
            // layoutArchitecture が書いている行なので、ファイル名は決め打ちしない。
            thrown.message.shouldNotBeNull() shouldContain "\"${thrown.role.qualifiedName}\""
            thrown.message.shouldNotBeNull() shouldContain "${thrown.role.declaredAt}"
        }
    }
})
