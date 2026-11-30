package me.tbsten.katachi.intellij.ide.gutter.annotator

import me.tbsten.katachi.intellij.testing.AnnotationFixtures

internal abstract class ViolationAnnotatorTestBase : AnnotatorTestBase() {
    internal val fileName = "HealthService.kt"

    internal val path get() = pathOf(fileName)

    internal val source = """
        package com.example.service

        internal class HealthService(private val repository: Int) {
            fun load(): Int = repository
        }

        class HealthCache
    """.trimIndent()

    internal fun openSource(text: String = source) = open(fileName, text)

    internal val rejectedHover = "katachi: \"${AnnotationFixtures.CONSTRAINT}\" (domain.Service) rejected HealthService — declared at ServiceRole.kt:94"
}
