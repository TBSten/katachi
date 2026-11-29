package me.tbsten.katachi.intellij.data.generate

import me.tbsten.katachi.intellij.data.gradle.GradleRunOutcome
import me.tbsten.katachi.intellij.model.ConflictChoice
import me.tbsten.katachi.intellij.model.ConflictQuestion
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.FakeFileSystem
import me.tbsten.katachi.intellij.testing.FakeGradleTaskRunner
import me.tbsten.katachi.intellij.testing.FakeRun
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.module

abstract class GenerationSessionTestBase {
    internal val fs = FakeFileSystem()

    internal val arch = module(":arch-a")

    internal val data = ROOT.resolve("data/src/main/kotlin/com/example/data")

    internal fun item(name: String) = GenerationItem(
        templateIds = listOf(TemplateId(arch.id, "data.$name")),
        module = arch,
        args = listOf("template" to "data.$name", "onExisting" to "fail", "name" to "User"),
        expectedPaths = listOf(data.resolve("User$name.kt")),
    )

    internal val items = listOf(item("Repository"), item("Service"), item("UseCase"))

    internal fun output(name: String, outcome: GradleRunOutcome = GradleRunOutcome.Succeeded) =
        FakeRun(ContractFixtures.outputLines(name, ROOT), outcome)

    internal fun failed(name: String) = output(name, GradleRunOutcome.Failed)

    internal fun session(runner: FakeGradleTaskRunner, answer: suspend (ConflictQuestion) -> ConflictChoice = { ConflictChoice.Stop }) =
        GenerationSession(runner, fs, answer)

    internal val silent = object : GenerationListener {}

    internal fun roleNames(runner: FakeGradleTaskRunner) =
        runner.requests.map { request -> request.tasks.single().args.first { it.first == "template" }.second }

    // -- One item covering several checked rows of the same module (design draft section 6, "IDE の複数選択"). --

    internal fun multiItem() = GenerationItem(
        templateIds = listOf(TemplateId(arch.id, "data.Repository"), TemplateId(arch.id, "data.RepositoryImpl")),
        module = arch,
        args = listOf("template" to "data.Repository,data.RepositoryImpl", "onExisting" to "fail", "name" to "User"),
        expectedPaths = listOf(data.resolve("UserRepository.kt"), data.resolve("UserRepositoryImpl.kt")),
    )
}
