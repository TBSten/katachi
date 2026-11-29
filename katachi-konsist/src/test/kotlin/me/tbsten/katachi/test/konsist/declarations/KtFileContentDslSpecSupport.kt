package me.tbsten.katachi.test.konsist.declarations

import me.tbsten.katachi.konsist.declarations.DeclarationListScope
import me.tbsten.katachi.konsist.declarations.TypeKind

/*
 * Every way of writing a line that the design of `ktFileContent { }` shows compiles, and builds the
 * model it means: a whole file, which kinds are allow lists, package, import, the kinds, modifiers
 * and annotations here; the rest in `KtFileContentDslDetailSpec`. The model is compared as a
 * whole, through `dump()`, so a field the line did not mean to set is caught as well as one it did.
 */

/** A name of the user's own for a combination of kinds: one extension, usable in both scopes. */
internal val DeclarationListScope.classOrInterface: TypeKind get() = `class` or `interface`
