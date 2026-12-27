package me.tbsten.katachi.filecontent.internal

import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintSubject
import me.tbsten.katachi.dsl.internal.KindedFileConstraint
import me.tbsten.katachi.filecontent.KatachiContentSkippedFilesException

// A constraint that knows which format it reads, so that another block on the same role can tell whether a file
// this block skips is read by it (a `ymlFileContent { }` next to a `yamlFileContent { }`).
internal class FormatFileConstraint(
    val format: ContentFormat,
    private val body: (FileConstraintSubject) -> List<FileConstraintFailure>,
) : FileConstraint {
    override fun evaluate(subject: FileConstraintSubject): List<FileConstraintFailure> = body(subject)
}

// A role covering `.yml` files, under a block that reads `.yaml` only, and no other block of the role reading them:
// those files would pass every check without being looked at, which is the failure `filesOfFormat` exists to refuse.
internal fun throwWhenSkippedFilesAreUnread(subject: FileConstraintSubject, format: ContentFormat) {
    if (format.skippedExtensions.isEmpty()) return
    val skipped = subject.files.filter { file -> format.skippedExtensions.any { file.endsWith(it) } }
    if (skipped.isEmpty()) return
    val readByAnother = subject.role.fileConstraints.any { declaration ->
        val reads = ((declaration.check as? KindedFileConstraint)?.inner as? FormatFileConstraint)?.format
        reads != null && skipped.all { file -> reads.extensions.any { file.endsWith(it) } }
    }
    if (readByAnother) return
    throw KatachiContentSkippedFilesException(
        role = subject.role.qualifiedName,
        constraintName = subject.name,
        declaredAt = subject.declaredAt,
        format = format.name,
        extensions = format.extensions,
        skippedExtensions = format.skippedExtensions,
        alternatives = format.alternatives,
        skipped = skipped,
    )
}
