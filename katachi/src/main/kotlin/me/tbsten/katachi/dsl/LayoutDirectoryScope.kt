package me.tbsten.katachi.dsl

import org.intellij.lang.annotations.Language

/**
 * Receiver of a directory block, `"..." { }`.
 *
 * `ignore()` lives here and nowhere else: it is only ever reachable with a directory of a
 * declared role around it, so "why is this not checked?" always has an answer in the
 * generated documentation. There is deliberately no project-wide `ignore`.
 *
 * ## Example 1: Allowing any file directly inside a directory, plus one named file
 * ```kt
 * layout {
 *   "generated" {
 *     description = "Code written by the build; do not edit by hand"
 *     anyFile()
 *     "README.md".file()
 *   }
 *   "build" { ignore() }
 * }
 * ```
 */
@KatachiDsl
public sealed interface LayoutDirectoryScope : LayoutScope {
    /**
     * One line saying which files belong here, shown when a role may live in more than one
     * place. It answers "which of these should I use?".
     */
    @get:Language("markdown")
    @set:Language("markdown")
    public var description: String?

    /**
     * Allows any file directly inside this directory.
     *
     * Subdirectories are **not** allowed: a file one level further down is still reported.
     * Write it out, because an empty block means the opposite and the two should not look
     * alike.
     */
    public fun anyFile()

    /**
     * Stops the check below this directory, at any depth.
     *
     * Different from [anyFile], which allows the files directly inside and nothing else.
     */
    public fun ignore()
}
