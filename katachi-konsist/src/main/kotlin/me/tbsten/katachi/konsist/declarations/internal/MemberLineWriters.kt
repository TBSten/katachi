package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.konsist.declarations.ClassBodyScopeImpl
import me.tbsten.katachi.konsist.declarations.ConstructorAllow
import me.tbsten.katachi.konsist.declarations.ConstructorRequired
import me.tbsten.katachi.konsist.declarations.EnumEntryAllow
import me.tbsten.katachi.konsist.declarations.EnumEntryRequired
import me.tbsten.katachi.konsist.declarations.MemberAllow
import me.tbsten.katachi.konsist.declarations.MemberRequired

// The lines of a class body reach the writer of the class line they are written in (see AllowWriter.kt).

internal val ConstructorAllow.allowWriter: AllowWriter
    get() = when (this) {
        is ClassBodyScopeImpl -> writer
    }

internal val ConstructorRequired.requiredWriter: AllowWriter
    get() = when (this) {
        is ClassBodyScopeImpl -> requiredWriter
    }

internal val EnumEntryAllow.allowWriter: AllowWriter
    get() = when (this) {
        is ClassBodyScopeImpl -> writer
    }

internal val EnumEntryRequired.requiredWriter: AllowWriter
    get() = when (this) {
        is ClassBodyScopeImpl -> requiredWriter
    }

internal val MemberAllow.allowWriter: AllowWriter
    get() = when (this) {
        is ClassBodyScopeImpl -> writer
    }

internal val MemberRequired.requiredWriter: AllowWriter
    get() = when (this) {
        is ClassBodyScopeImpl -> requiredWriter
    }
