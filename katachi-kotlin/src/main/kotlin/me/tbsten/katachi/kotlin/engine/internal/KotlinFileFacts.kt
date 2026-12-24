package me.tbsten.katachi.kotlin.engine.internal

import me.tbsten.katachi.InternalKatachiApi

/**
 * What one Kotlin file writes, as the engine read it: texts are as written, and nothing is inferred.
 *
 * ## Example 1: the package and the top-level names of a file
 * ```kt
 * val facts = engine.readSyntax("User.kt", "package com.example\n\nclass User\nfun userOf(id: Int): User = TODO()")
 * facts.packageName                    // "com.example"
 * facts.declarations.map { it.name }   // ["User", "userOf"]
 * ```
 *
 * @property path the file, as the caller named it.
 * @property packageName `null` when the file writes no package.
 * @property packageLine 1-based, `null` when the file writes no package.
 * @property syntaxErrorCount how many places the parser could not read; the rest of the answer is its best effort around them.
 */
@InternalKatachiApi
public class KotlinFileFacts(
    public val path: String,
    public val packageName: String?,
    public val packageLine: Int?,
    public val imports: List<KotlinImportFacts>,
    public val fileAnnotations: List<KotlinAnnotationFacts>,
    public val declarations: List<KotlinDeclarationFacts>,
    public val syntaxErrorCount: Int,
)

/**
 * One `import` line.
 *
 * ## Example 1: a wildcard import
 * ```kt
 * // import com.example.model.*
 * KotlinImportFacts(path = "com.example.model", alias = null, isWildcard = true, line = 3)
 * ```
 *
 * @property path the imported name without a trailing `.*`.
 * @property alias the name after `as`, or `null`.
 */
@InternalKatachiApi
public class KotlinImportFacts(
    public val path: String,
    public val alias: String?,
    public val isWildcard: Boolean,
    public val line: Int,
)

/**
 * One annotation as written, `@` and arguments included.
 *
 * ## Example 1: a file annotation
 * ```kt
 * KotlinAnnotationFacts(text = "@file:Suppress(\"unused\")", line = 1, resolvedName = "kotlin.Suppress")
 * ```
 *
 * @property resolvedName the annotation class's qualified name; `null` from [KotlinEngine.readSyntax] and where it does not resolve.
 */
@InternalKatachiApi
public class KotlinAnnotationFacts(
    public val text: String,
    public val line: Int,
    public val resolvedName: String?,
)

/**
 * A type as written, and what it resolves to.
 *
 * ## Example 1: the same text, two different types
 * ```kt
 * KotlinTypeFacts(text = "List<User>", resolved = "kotlin.collections.List<com.example.domain.User>")
 * KotlinTypeFacts(text = "List<User>", resolved = "kotlin.collections.List<com.example.legacy.User>")
 * ```
 *
 * @property resolved qualified names all the way down; `null` from [KotlinEngine.readSyntax] and where a name does not resolve.
 */
@InternalKatachiApi
public class KotlinTypeFacts(
    public val text: String,
    public val resolved: String?,
)
