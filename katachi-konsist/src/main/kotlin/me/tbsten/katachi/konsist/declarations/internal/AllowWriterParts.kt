package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.konsist.declarations.DeclarationAllow
import me.tbsten.katachi.konsist.declarations.AnythingElseAllowPart2
import me.tbsten.katachi.konsist.declarations.TypeAliasRequiredPart2
import me.tbsten.katachi.konsist.declarations.TypeAliasAllowPart2
import me.tbsten.katachi.konsist.declarations.TypeRequiredPart2
import me.tbsten.katachi.konsist.declarations.TypeAllowPart2
import me.tbsten.katachi.konsist.declarations.PropertyRequiredPart3
import me.tbsten.katachi.konsist.declarations.PropertyRequiredPart2
import me.tbsten.katachi.konsist.declarations.PropertyAllowPart3
import me.tbsten.katachi.konsist.declarations.PropertyAllowPart2
import me.tbsten.katachi.konsist.declarations.FunctionRequiredPart3
import me.tbsten.katachi.konsist.declarations.FunctionRequiredPart2
import me.tbsten.katachi.konsist.declarations.FunctionAllowPart3
import me.tbsten.katachi.konsist.declarations.FunctionAllowPart2
import me.tbsten.katachi.konsist.declarations.FunInterfaceRequiredPart2
import me.tbsten.katachi.konsist.declarations.FunInterfaceAllowPart2
import me.tbsten.katachi.konsist.declarations.DeclarationRequired

// The overloads kept in the `*Part2` interfaces reach the writer the same way as the first ones do (see AllowWriter.kt).

internal val FunInterfaceAllowPart2.allowWriter: AllowWriter
    get() = when (this) {
        is DeclarationAllow -> writerOf(this)
    }

internal val FunInterfaceRequiredPart2.requiredWriter: AllowWriter
    get() = when (this) {
        is DeclarationRequired -> requiredWriterOf(this)
    }

internal val FunctionAllowPart2.allowWriter: AllowWriter
    get() = when (this) {
        is DeclarationAllow -> writerOf(this)
    }

internal val FunctionAllowPart3.allowWriter: AllowWriter
    get() = when (this) {
        is DeclarationAllow -> writerOf(this)
    }

internal val FunctionRequiredPart2.requiredWriter: AllowWriter
    get() = when (this) {
        is DeclarationRequired -> requiredWriterOf(this)
    }

internal val FunctionRequiredPart3.requiredWriter: AllowWriter
    get() = when (this) {
        is DeclarationRequired -> requiredWriterOf(this)
    }

internal val PropertyAllowPart2.allowWriter: AllowWriter
    get() = when (this) {
        is DeclarationAllow -> writerOf(this)
    }

internal val PropertyAllowPart3.allowWriter: AllowWriter
    get() = when (this) {
        is DeclarationAllow -> writerOf(this)
    }

internal val PropertyRequiredPart2.requiredWriter: AllowWriter
    get() = when (this) {
        is DeclarationRequired -> requiredWriterOf(this)
    }

internal val PropertyRequiredPart3.requiredWriter: AllowWriter
    get() = when (this) {
        is DeclarationRequired -> requiredWriterOf(this)
    }

internal val TypeAllowPart2.allowWriter: AllowWriter
    get() = when (this) {
        is DeclarationAllow -> writerOf(this)
    }

internal val TypeRequiredPart2.requiredWriter: AllowWriter
    get() = when (this) {
        is DeclarationRequired -> requiredWriterOf(this)
    }

internal val TypeAliasAllowPart2.allowWriter: AllowWriter
    get() = when (this) {
        is DeclarationAllow -> writerOf(this)
    }

internal val TypeAliasRequiredPart2.requiredWriter: AllowWriter
    get() = when (this) {
        is DeclarationRequired -> requiredWriterOf(this)
    }

internal val AnythingElseAllowPart2.allowWriter: AllowWriter
    get() = when (this) {
        is DeclarationAllow -> writerOf(this)
    }
