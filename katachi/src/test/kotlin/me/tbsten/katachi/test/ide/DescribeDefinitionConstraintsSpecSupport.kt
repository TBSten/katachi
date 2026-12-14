package me.tbsten.katachi.test.ide

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintSubject
import me.tbsten.katachi.dsl.internal.DeclarationExplaining
import me.tbsten.katachi.dsl.internal.DeclarationExplanation
import me.tbsten.katachi.dsl.internal.DeclarationVerdict
import me.tbsten.katachi.dsl.internal.FileDeclarationsExplanation
import me.tbsten.katachi.dsl.internal.RuleExplanation

/*
 * The constraints the synthetic definitions in DescribeDefinitionSpecSupport use. Each is a
 * named object rather than a lambda, so `checkClass` reads the same in the golden whatever the
 * compiler calls a lambda.
 */

/** A constraint that never rejects anything, the `custom` backend of the golden. */
internal object AcceptEverything : FileConstraint {
    override fun evaluate(subject: FileConstraintSubject): List<FileConstraintFailure> = emptyList()
}

/**
 * A constraint that explains itself as `ktFileContent { }` would, without Konsist: every file's
 * one declaration is named after the file and allowed by a line written in [SITE], except a file
 * whose name ends in `Bad`, which is unexpected and misses its line, and a file named `Broken.kt`,
 * which could not be explained.
 */
internal object ExplainByFileName : FileConstraint, DeclarationExplaining {
    val SITE: DeclarationSite = DeclarationSite("ExplainingRole.kt", 21)

    override fun evaluate(subject: FileConstraintSubject): List<FileConstraintFailure> = emptyList()

    override fun explainDeclarations(subject: FileConstraintSubject): List<FileDeclarationsExplanation> =
        subject.files.filter { it.endsWith(".kt") }.map { file ->
            val name = file.substringAfterLast('/').removeSuffix(".kt")
            val rule = RuleExplanation(text = "class $name", declaredAt = SITE)
            when {
                name == "Broken" -> FileDeclarationsExplanation(file, false, emptyList(), emptyList(), "IllegalStateException: no rules for Broken")
                name.endsWith("Bad") -> FileDeclarationsExplanation(
                    file = file,
                    declarationsChecked = true,
                    declarations = listOf(DeclarationExplanation("fun", name, 3, DeclarationVerdict.Unexpected, emptyList(), null)),
                    missing = listOf(RuleExplanation(text = "class ${name.removeSuffix("Bad")}", declaredAt = SITE)),
                    unexplainedReason = null,
                )
                else -> FileDeclarationsExplanation(
                    file = file,
                    declarationsChecked = true,
                    declarations = listOf(DeclarationExplanation("class", name, 3, DeclarationVerdict.Allowed, listOf(rule), null)),
                    missing = emptyList(),
                    unexplainedReason = null, packageLine = me.tbsten.katachi.dsl.internal.PackageExplanation("com.example", 1, DeclarationVerdict.Allowed, listOf(RuleExplanation("package(\"com.**\")", SITE))), imports = listOf(me.tbsten.katachi.dsl.internal.ImportExplanation("java.util.List", 2, DeclarationVerdict.Unexpected, emptyList())),
                )
            }
        }
}

/** A constraint that claims to explain itself and throws when asked to. */
internal object ExplainingThrows : FileConstraint, DeclarationExplaining {
    override fun evaluate(subject: FileConstraintSubject): List<FileConstraintFailure> = emptyList()

    override fun explainDeclarations(subject: FileConstraintSubject): List<FileDeclarationsExplanation> =
        throw IllegalStateException("cannot explain ${subject.role.qualifiedName}\nsecond line")
}
