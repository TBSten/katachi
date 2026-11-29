package me.tbsten.katachi.test.konsist.declarations

/** The receiver of an extension, written between the kind and the name of a line: how it matches, what refuses it, how it is shown. */

internal fun ktFileContentReceiverKt(body: String): String = "package com.example\n\n" + body.trimIndent() + "\n"
