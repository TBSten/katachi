package me.tbsten.katachi.test.konsist.declarations

/**
 * The calls chained after a line that ask about a detail of its declaration: context parameters, type parameters,
 * accessors, the delegate, the backing field, the primary constructor, the KDoc and the body. Each is asked about only
 * when written.
 */

internal fun ktFileContentDetailKt(body: String): String = "package com.example\n\n" + body.trimIndent() + "\n"
