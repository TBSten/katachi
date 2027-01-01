package me.tbsten.katachi.konsist.declarations.internal

import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.konsist.declarations.KtFileContentLineProblem

// The message of KatachiKtFileContentLineException: what is wrong, why, and how to fix it.
internal fun lineMessage(problem: KtFileContentLineProblem, line: String, at: DeclarationSite, parameter: String?): String {
    val (what, why, how) = when (problem) {
        KtFileContentLineProblem.ExceptWithoutNot -> Triple(
            ".except(...) on line \"$line\" at $at has no effect.",
            "except narrows a prohibited line; an allowed line already allows only what it matches.",
            "Start the line with not., or remove .except(...).",
        )

        KtFileContentLineProblem.ExceptWithoutNames -> Triple(
            ".except() on line \"$line\" at $at names no pattern.",
            "except lists what a prohibited line lets through, and an empty list lets nothing through.",
            "Pass at least one pattern, or remove .except().",
        )

        KtFileContentLineProblem.BodyWrittenTwice -> Triple(
            "Line \"$line\" at $at is given a { } twice.",
            "A class line has one body: the { } after allow(...) and the { } after .superclass(...) would both list its members.",
            "Write the members in one of the two { }.",
        )

        KtFileContentLineProblem.BodyOnProhibited -> Triple(
            "Line \"$line\" at $at prohibits a declaration and also lists its members.",
            "A declaration a not. line matches is reported whatever its members are, so the { } would never be read.",
            "Remove the { }, or remove not. if the line is meant to allow the declaration.",
        )

        KtFileContentLineProblem.ParametersWrittenTwice -> Triple(
            "Line \"$line\" at $at writes its parameters twice.",
            "A function has one parameter list: the \"name: Type\" parameters in (...) after the name, or anyArgs().",
            "Keep one of the two.",
        )

        KtFileContentLineProblem.ParameterWithoutName -> parameterWithoutNameMessage(line, at, parameter)

        KtFileContentLineProblem.ParameterWithoutDefaultValue -> parameterWithoutDefaultValueMessage(line, at, parameter)

        KtFileContentLineProblem.ParameterWithoutType -> parameterWithoutTypeMessage(line, at, parameter)

        KtFileContentLineProblem.ReturnTypeWrittenTwice -> Triple(
            "Line \"$line\" at $at writes .returns(...) twice.",
            "A function has one return type.",
            "Keep one .returns(...).",
        )

        KtFileContentLineProblem.ActualsWithoutSourceSets -> Triple(
            "Line \"$line\" at $at names no source set to look for the actual declarations in.",
            "Each source set is the name of a directory under src/, such as androidMain, without a path.",
            "Write the source sets, such as actualsIn(\"androidMain\", \"iosMain\").",
        )

        KtFileContentLineProblem.DetailWrittenTwice -> Triple(
            "Line \"$line\" at $at writes .${parameter.orEmpty()}(...) twice.",
            "A line asks one thing of each detail of its declaration.",
            "Keep one .${parameter.orEmpty()}(...), with everything it asks for.",
        )

        KtFileContentLineProblem.DetailNotForKind -> Triple(
            "Line \"$line\" at $at writes .${parameter.orEmpty()}(...), which no declaration of its kind has.",
            "A val has no setter, and only a class has a primary constructor.",
            "Remove .${parameter.orEmpty()}(...), or write it on a line of a kind that has it.",
        )

        KtFileContentLineProblem.DetailModifiers -> Triple(
            "Line \"$line\" at $at gives .${parameter.orEmpty()}(...) modifiers it does not take.",
            "A setter or a primary constructor is asked about one visibility.",
            "Write one visibility, such as .${parameter.orEmpty()}(private), without or, .optional() or annotated(...).",
        )

        KtFileContentLineProblem.SuperclassWithoutNames -> Triple(
            ".superclass() on line \"$line\" at $at names no supertype.",
            "superclass lists the supertypes a declaration must have, and an empty list asks for nothing.",
            "Pass at least one name, or remove .superclass().",
        )

        KtFileContentLineProblem.AnnotatedWithoutNames -> Triple(
            "$line at $at names no annotation.",
            "annotated lists the annotations a declaration must carry, and an empty list asks for nothing.",
            "Pass at least one name, such as annotated(\"Composable\"), or remove it.",
        )

        KtFileContentLineProblem.DanglingModifiers -> Triple(
            "\"$line\" at $at is not passed to allow(...) or required(...).",
            "A modifier, an annotation or a kind writes nothing on a line of its own: it does not apply to the " +
                "next line, so it would be ignored.",
            "Pass it to allow(...) or required(...) on the same line, such as allow(annotated(\"Inject\"), `class`, \"Name\") or " +
                "allow(private, anythingElse), or remove it.",
        )

        KtFileContentLineProblem.AnythingElseAfterNot -> Triple(
            "Line \"$line\" at $at prohibits anythingElse.",
            "allow(anythingElse) allows what no other line matches; after not. it names nothing in particular to prohibit.",
            "Write what to prohibit as lines of their own, such as not.allow(private, `fun`, \"*\"), or remove not.",
        )

        KtFileContentLineProblem.OptionalAnnotation -> Triple(
            "\"$line\" at $at makes an annotation optional.",
            "An annotation the line does not write is not asked about, so an optional one would ask for nothing.",
            "Remove the annotation, or remove .optional() if the declaration has to carry it.",
        )

        KtFileContentLineProblem.OptionalTwice -> Triple(
            "\"$line\" at $at writes .optional() twice.",
            "A modifier is either required or optional; a second .optional() says nothing more.",
            "Keep one .optional().",
        )

        KtFileContentLineProblem.OptionalInsideOr -> Triple(
            "\"$line\" at $at puts .optional() on one side of an or.",
            "An or asks for one of its modifiers, so only the whole or can be made optional.",
            "Put .optional() on the whole or, such as (internal or private).optional(), or write the optional " +
                "modifier as a value of its own.",
        )

        KtFileContentLineProblem.OptionalOnAnythingElse -> Triple(
            "Line \"$line\" at $at has a .optional() modifier on allow(..., anythingElse).",
            "allow(..., anythingElse) asks only for the modifiers it writes and lets any other be there, so an " +
                "optional one changes nothing.",
            "Remove the .optional() modifier.",
        )

        KtFileContentLineProblem.OptionalAfterNot -> Triple(
            "Line \"$line\" at $at has a .optional() modifier after not.",
            "A not. line prohibits what carries the modifiers it writes, whatever else the declaration carries, so " +
                "an optional one changes nothing.",
            "Remove the .optional() modifier.",
        )

        KtFileContentLineProblem.CountWithoutBounds -> Triple(
            ".count() on line \"$line\" at $at has neither a minimum nor a maximum.",
            "count asks how many declarations the line holds, and with no bound it asks nothing.",
            "Write a range such as .count(2..10), or .count(min = 2), .count(max = 10), or remove .count().",
        )

        KtFileContentLineProblem.CountOutOfRange -> Triple(
            "Line \"$line\" at $at writes ${parameter.orEmpty()}, which no number of declarations satisfies.",
            "A count has a minimum of zero or more and a maximum of one or more that is not below the minimum.",
            "Write a range such as .count(2..10); to allow none, remove the line or prohibit the declaration with not.allow(...).",
        )

        KtFileContentLineProblem.CountOnProhibited -> Triple(
            "Line \"$line\" at $at prohibits a declaration and also counts it.",
            "A declaration a not. line matches is reported whatever their number, so the count would never be read.",
            "Remove .count(...), or remove not. if the line is meant to allow declarations.",
        )

        KtFileContentLineProblem.OutsideItsBlock -> Triple(
            "Line \"$line\" at $at is written with a value that belongs to another block.",
            "A line goes to the block whose vocabulary built it, so a value kept in a variable would put it " +
                "somewhere other than where it is written, or into an evaluation that has already ended.",
            "Write the line with the vocabulary of the block it is in, such as allow(private, anythingElse) directly " +
                "inside the { } of the class.",
        )
    }
    return listOf(what, why, how).joinToString("\n")
}
