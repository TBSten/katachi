package me.tbsten.katachi.test.konsist.declarations

import me.tbsten.katachi.konsist.declarations.DeclarationAllow
import me.tbsten.katachi.konsist.declarations.Modifiers
import me.tbsten.katachi.konsist.declarations.PropertyKind
import me.tbsten.katachi.konsist.declarations.PropertyLine

internal fun allowExtensionProperty(on: DeclarationAllow, m: List<Modifiers>, kind: PropertyKind, receiver: String, name: String, type: String): PropertyLine = when (m.size) {
    0 -> on.allow(kind, receiver, name)
    1 -> on.allow(m[0], kind, receiver, name)
    2 -> on.allow(m[0], m[1], kind, receiver, name)
    3 -> on.allow(m[0], m[1], m[2], kind, receiver, name)
    4 -> on.allow(m[0], m[1], m[2], m[3], kind, receiver, name)
    5 -> on.allow(m[0], m[1], m[2], m[3], m[4], kind, receiver, name)
    6 -> on.allow(m[0], m[1], m[2], m[3], m[4], m[5], kind, receiver, name)
    7 -> on.allow(m[0], m[1], m[2], m[3], m[4], m[5], m[6], kind, receiver, name)
    8 -> on.allow(m[0], m[1], m[2], m[3], m[4], m[5], m[6], m[7], kind, receiver, name)
    9 -> on.allow(m[0], m[1], m[2], m[3], m[4], m[5], m[6], m[7], m[8], kind, receiver, name)
    10 -> on.allow(m[0], m[1], m[2], m[3], m[4], m[5], m[6], m[7], m[8], m[9], kind, receiver, name)
    else -> error("allow(...) takes at most 10 modifiers: $m")
}.withType(type)

/** The line with `.type(...)` chained after it when [type] is given. */
internal fun PropertyLine.withType(type: String?): PropertyLine = if (type == null) this else type(type)
