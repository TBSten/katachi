package me.tbsten.katachi.konsist.declarations

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.KatachiDsl

/**
 * Receiver of the `{ }` of a class, interface or object line: the members of that declaration,
 * with the same vocabulary as directly in the file, and the words of what only a class body holds
 * ([MemberVocabulary]). Members are functions, properties (those of a primary constructor included),
 * type aliases, nested classes, interfaces and objects (companion objects included), enum entries,
 * secondary constructors and `init` blocks -- not the primary constructor (asked with
 * `.primaryConstructor(...)`) or what is inherited.
 *
 * ## Example 1: what a use case interface and its implementation hold
 * ```kt
 * ktFileContent {
 *     `package`("com.example.domain")
 *     required(`interface`, fileName) {
 *         required(operator, `fun`, "invoke")
 *     }
 *     required(`class`, "Default$fileName").superclass(fileName) {
 *         required(override, `fun`, "invoke")
 *         allow(private, anythingElse)
 *     }
 * }
 * ```
 */
@KatachiDsl
@ExperimentalKatachiApi
public sealed interface ClassBodyScope : DeclarationListScope, MemberVocabulary, MemberAllow, MemberRequired
