package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.writeText

/** Continues [RunScriptSpec]. */
class RunScriptPart2Spec : FreeSpec({
    "scaffold --dry-run は何も書かずに作る内容を出す" {
        val project = createTempDirectory("katachi-project-")
        project.resolve("settings.gradle.kts").writeText("rootProject.name = \"p\"\ninclude(\":app\")\n")
        project.resolve("build.gradle.kts").writeText("plugins {\n    kotlin(\"jvm\") version \"2.4.10\" apply false\n}\n")
        project.resolve("app").createDirectories()
        val run = runCapturing(project, listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0", "--dry-run"), env = mapOf("JAVA_HOME" to System.getProperty("java.home")))
        run.status shouldBe 0
        run.out shouldContain "include 追加: yes"
        run.out shouldContain "--dry-run のため何も書きませんでした。"
        project.resolve("architecture-test").exists() shouldBe false
    }

    "scaffold は --package が無ければ例つきで止まる" {
        val run = runCapturing(createTempDirectory("katachi-project-"), listOf("scaffold"))
        run.status shouldBe 1
        run.err shouldContain "--package が必要です（例: --package com.example.app）"
    }
})
