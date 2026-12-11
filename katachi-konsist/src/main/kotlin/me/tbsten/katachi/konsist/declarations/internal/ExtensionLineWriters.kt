package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.konsist.declarations.DeclarationAllow
import me.tbsten.katachi.konsist.declarations.DeclarationRequired
import me.tbsten.katachi.konsist.declarations.ExtensionFunctionAllow
import me.tbsten.katachi.konsist.declarations.ExtensionFunctionRequired
import me.tbsten.katachi.konsist.declarations.ExtensionPropertyAllow
import me.tbsten.katachi.konsist.declarations.ExtensionPropertyRequired

// The extension lines reach the writer the same way as the other lines do (see AllowWriter.kt).

internal val ExtensionFunctionAllow.allowWriter: AllowWriter
    get() = when (this) {
        is DeclarationAllow -> writerOf(this)
    }

internal val ExtensionFunctionRequired.requiredWriter: AllowWriter
    get() = when (this) {
        is DeclarationRequired -> requiredWriterOf(this)
    }

internal val ExtensionPropertyAllow.allowWriter: AllowWriter
    get() = when (this) {
        is DeclarationAllow -> writerOf(this)
    }

internal val ExtensionPropertyRequired.requiredWriter: AllowWriter
    get() = when (this) {
        is DeclarationRequired -> requiredWriterOf(this)
    }
