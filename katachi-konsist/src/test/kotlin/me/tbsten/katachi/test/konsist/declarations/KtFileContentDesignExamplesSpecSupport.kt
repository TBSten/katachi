package me.tbsten.katachi.test.konsist.declarations

import me.tbsten.katachi.konsist.declarations.DeclarationListScope
import me.tbsten.katachi.konsist.declarations.TypeKind

/**
 * The examples of design.md, run end to end over real files with `FileConstraintCheck()`: a file
 * written the way the example means passes, and one that breaks it fails with what the example
 * says. Each failure is written as `<path>: <declaration> (line <n>) | <label>: <text> | ...`.
 */

/** A user's own name for a kind, written as design.md 2.3 suggests. */
internal val DeclarationListScope.ktFileContentDesignExamplesClassOrInterface: TypeKind get() = `class` or `interface`
