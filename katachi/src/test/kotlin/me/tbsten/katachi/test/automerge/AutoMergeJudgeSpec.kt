@file:OptIn(ExperimentalKatachiApi::class)

package me.tbsten.katachi.test.automerge

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import java.nio.file.Files
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.automerge.AutoMergeJudge
import me.tbsten.katachi.automerge.KatachiUnknownAutoMergeAllowException
import me.tbsten.katachi.automerge.autoMerge
import me.tbsten.katachi.automerge.internal.AutoMergeInput
import me.tbsten.katachi.automerge.internal.judgeAutoMerge
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.processor.internal.process

class AutoMergeJudgeSpec : FreeSpec({
    val arch = architecture {
        files = wholeTree()
        "Docs".group {
            autoMerge = true
            "Guide".role { layout { "docs" / "*.md".file() } }
            "Snippet".role {
                autoMerge = false
                layout { "docs" / "*.kt".file() }
            }
            "Site".role {
                layout {
                    "site" {
                        "*.mjs".file()
                        "src".ignore()
                    }
                }
            }
        }
        "Domain".group {
            "UseCase".role { layout { "domain" / "*UseCase.kt".file() } }
            "Model".role {
                autoMerge = true
                layout { "domain" / "*Model.kt".file() }
            }
        }
        "Root".role {
            layout {
                "gradlew".file()
                ".gitignore".file()
                "generated".ignore()
            }
        }
    }
    fun role(name: String) = arch.allRoles.single { it.qualifiedName == name }
    fun judge(vararg roles: String, allow: List<String> = emptyList()) =
        judgeAutoMerge(arch, AutoMergeInput(roles.map(::role)), allow)

    "group の autoMerge を Role が受け継ぎ、そういう Role だけの変更はレビューが要らない" {
        val verdict = judge("Docs.Guide")
        verdict.shouldReview shouldBe false
        verdict.reasons shouldBe emptyList()
        verdict.changedRoles shouldContainExactly listOf("Docs.Guide")
    }

    "Role に書いた値が group の値に勝つ（false で外す・true で入れる）" {
        judge("Docs.Snippet").shouldReview shouldBe true
        judge("Domain.Model").shouldReview shouldBe false
    }

    "何も書いていない Role が 1 つでも混ざるとレビューが要り、理由にその Role が出る" {
        val verdict = judge("Docs.Guide", "Domain.UseCase")
        verdict.shouldReview shouldBe true
        verdict.reasons.single() shouldContain "Domain.UseCase"
    }

    "allow に書いた group・Role は autoMerge として数える。知らない名前は名前の一覧つきで止まる" {
        judge("Domain.UseCase", allow = listOf("Domain")).shouldReview shouldBe false
        judge("Domain.UseCase", allow = listOf("Domain.UseCase")).shouldReview shouldBe false
        val failure = shouldThrow<KatachiUnknownAutoMergeAllowException> { judge("Docs.Guide", allow = listOf("Nope")) }
        failure.message shouldContain "Nope"
        failure.message shouldContain "Domain.UseCase"
    }

    "Role に入らないファイル・どの Role も ignore していない場所のファイル・Role に入らない削除・変更なしは、それぞれ理由になる" {
        val verdict = judgeAutoMerge(
            arch,
            AutoMergeInput(emptyList(), noRoleFileCount = 2, noRoleDeletedFileCount = 1, unownedIgnoredFileCount = 3),
        )
        verdict.shouldReview shouldBe true
        verdict.reasons shouldHaveSize 4
    }

    "ignore の下のファイルは、その ignore() を書いた Role の autoMerge に従う" {
        val siteOnly = judgeAutoMerge(arch, AutoMergeInput(emptyList(), ignoringRoles = listOf(role("Docs.Site"))))
        siteOnly.shouldReview shouldBe false
        siteOnly.changedRoles shouldContainExactly listOf("Docs.Site")

        val generated = judgeAutoMerge(arch, AutoMergeInput(listOf(role("Docs.Guide")), ignoringRoles = listOf(role("Root"))))
        generated.shouldReview shouldBe true
        generated.reasons.single() shouldContain "Root"
    }

    "processor は ignore の下の変更を、ignore() を書いた Role の変更として判定する" {
        withRepository { repo ->
            repo.write("site/astro.config.mjs", "export default {}\n")
            repo.write("site/src/index.mdx", "# home\n")
            repo.write("generated/out.txt", "a\n")
            repo.commit("initial")
            repo.write("site/src/index.mdx", "# home\nmore\n")
            repo.commit("site pages only")
            repo.write("generated/out.txt", "b\n")
            repo.commit("generated")

            val out = repo.dir.resolve("out/verdict.json")
            val sitePages = arch.process(
                AutoMergeJudge,
                AutoMergeJudge.Args(before = "HEAD~2", after = "HEAD~1", outputFile = out.path),
                RealFileSystem(repo.dir),
            ).getOrThrow()
            sitePages.shouldReview shouldBe false
            sitePages.changedRoles shouldContainExactly listOf("Docs.Site")

            val generated = arch.process(
                AutoMergeJudge,
                AutoMergeJudge.Args(before = "HEAD~1", after = "HEAD", outputFile = out.path),
                RealFileSystem(repo.dir),
            ).getOrThrow()
            generated.shouldReview shouldBe true
            generated.reasons.single() shouldContain "Root"
        }
    }

    "processor は git の差分から判定し、要レビューでも成功して verdict の JSON を書く" {
        withRepository { repo ->
            repo.write("docs/intro.md", "# intro\n")
            repo.write("domain/GetUserUseCase.kt", "class GetUserUseCase\n")
            repo.commit("initial")
            repo.write("docs/intro.md", "# intro\nmore\n")
            repo.commit("docs only")
            repo.write("domain/GetUserUseCase.kt", "class GetUserUseCase { }\n")
            repo.write("notes.txt", "no role\n")
            repo.commit("domain and a file in no role")

            val out = repo.dir.resolve("out/verdict.json")
            val docsOnly = arch.process(
                AutoMergeJudge,
                AutoMergeJudge.Args(before = "HEAD~2", after = "HEAD~1", outputFile = out.path),
                RealFileSystem(repo.dir),
            ).getOrThrow()
            docsOnly.shouldReview shouldBe false
            docsOnly.changedRoles shouldContainExactly listOf("Docs.Guide")
            out.readText() shouldContain "\"shouldReview\": false"

            val mixed = arch.process(
                AutoMergeJudge,
                AutoMergeJudge.Args(before = "HEAD~1", after = "HEAD", outputFile = out.path),
                RealFileSystem(repo.dir),
            ).getOrThrow()
            mixed.shouldReview shouldBe true
            mixed.reasons shouldHaveSize 2
            out.readText() shouldContain "\"shouldReview\": true"
            out.readText() shouldContain "Domain.UseCase"
        }
    }
})

private class Repository(val dir: File) {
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

private inline fun withRepository(block: (Repository) -> Unit) {
    val dir = Files.createTempDirectory("katachi-auto-merge").toFile()
    try {
        val repo = Repository(dir)
        repo.git("init", "-q")
        repo.write("gradlew", "")
        repo.write(".gitignore", "out/\n")
        block(repo)
    } finally {
        dir.deleteRecursively()
    }
}
