@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.Violation

/**
 * `ktFileContent { }` registered as a constraint and run by `FileConstraintCheck()`: the block runs
 * once per covered file with that file's `fileName` and `captureValue`, and what is wrong with the
 * definition comes out as `[UncheckedFileConstraint]`.
 *
 * The sources satisfy the rules they are checked against, so these hold whether or not the
 * matching rejects anything.
 */

/** `class <name>`, in a package of its own: one file whose only declaration is named [name]. */
internal fun ktFileContentEvaluationClassNamed(name: String): String = "package com.example\n\nclass $name\n"

/** The one `[UncheckedFileConstraint]` of [violations]. */
internal fun List<Violation>.singleUnchecked(): UncheckedFileConstraint {
    val unchecked = filterIsInstance<UncheckedFileConstraint>()
    unchecked.size shouldBe 1
    return unchecked.single()
}
