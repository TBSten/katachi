package me.tbsten.katachi.check.internal

import me.tbsten.katachi.check.KatachiFileConstraintSubjectException
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.internal.DeclaredFileConstraint
import me.tbsten.katachi.internal.catching
import me.tbsten.katachi.processor.internal.ProjectWalk

// Caught per constraint: one broken rule must not take the answers of the other rules with it.
internal fun violationsOf(
    walk: ProjectWalk,
    declared: DeclaredFileConstraint,
    files: List<String>,
): List<Violation> {
    // Nothing to be about. Not a violation and not a warning either: a place with no files yet
    // is what `layout { }` already treats as normal, and `UncheckedFileConstraintReason` dropped
    // `NoMatchingFiles` for that same reason. A warning here would fire on every healthy young
    // module and teach the reader to skip the section the real warnings live in. It counts as
    // seen, so `NotEvaluated` does not fire either.
    if (files.isEmpty()) return emptyList()

    val order = files.withIndex().associate { (index, file) -> file to index }
    val subject = fileConstraintSubjectOf(walk, declared, files)
    val failures = catching {
        val answered = declared.check.evaluate(subject)
        // A backend answering about files it was never handed has no way of noticing that on
        // its own. Dropping those answers silently would turn a backend that has stopped
        // seeing the right files into a rule that looks satisfied.
        val outside = answered.map { it.file }.filterNot { it in order }.distinct()
        if (outside.isNotEmpty()) {
            throw KatachiFileConstraintSubjectException(
                role = declared.role.qualifiedName,
                constraintName = declared.name,
                declaredAt = declared.declaredAt,
                outside = outside,
                projectRoot = walk.projectRoot,
            )
        }
        answered
    }.getOrElse { cause ->
        return listOf(uncheckedFileConstraintOf(declared, UncheckedFileConstraintReason.Failed, cause))
    }

    val seen = LinkedHashSet<FileConstraintFailure>()
    return failures
        // One declaration rejected twice by one block is one violation.
        .filter { seen.add(it) }
        .sortedBy { order.getValue(it.file) }
        .map { failure ->
            UnsatisfiedFileConstraint(
                path = failure.file,
                declaration = failure.declaration,
                line = failure.line,
                role = declared.role,
                constraintName = declared.name,
                layoutPath = declared.layoutPath,
                declaredAt = declared.declaredAt,
                reasons = failure.reasons,
                allowed = failure.allowed,
                howToFix = failure.howToFix,
                ruleDeclaredAt = failure.ruleDeclaredAt,
            )
        }
}
