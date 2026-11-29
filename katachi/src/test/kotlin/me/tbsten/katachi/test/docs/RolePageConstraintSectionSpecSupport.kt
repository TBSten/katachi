package me.tbsten.katachi.test.docs

import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.FileConstraintDocumentContext
import me.tbsten.katachi.dsl.FileConstraintExampleFile
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintSubject

/**
 * The section a constraint writes about itself on its role's page
 * ([FileConstraint.documentSection]), and the example file it is told about.
 *
 * Most cases build the pages through [documents], over a tree that refuses to be read: a page
 * whose constraints never ask for an example file must not list the project.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.docs` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまい、
 * 宣言位置が kotest 内部を指すようになる。
 */

/** A constraint that rejects nothing and writes [section] about itself. */
internal class DescribedConstraint(
    private val section: (FileConstraintDocumentContext) -> String?,
) : FileConstraint {
    override fun evaluate(subject: FileConstraintSubject): List<FileConstraintFailure> = emptyList()

    override fun documentSection(context: FileConstraintDocumentContext): String? = section(context)
}

/** A constraint that keeps the example file it was told about, and writes a section naming it. */
internal class ExampleRecordingConstraint : FileConstraint {
    var example: FileConstraintExampleFile? = null

    override fun evaluate(subject: FileConstraintSubject): List<FileConstraintFailure> = emptyList()

    override fun documentSection(context: FileConstraintDocumentContext): String {
        val file = context.exampleFile
        example = file
        return "## Example file\n\n`${file.fileName}`"
    }
}
