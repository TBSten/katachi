package me.tbsten.katachi.template.internal

import me.tbsten.katachi.dsl.internal.evaluateTemplate
import me.tbsten.katachi.processor.ArchitectureDeclarationContext
import me.tbsten.katachi.dsl.internal.templateParameterNames

// The --arg names `--arg template=` asks for (see GenerateCodeFromTemplate.undeclaredArgNames).
internal fun templateArgNamesOf(raw: String, context: ArchitectureDeclarationContext): Set<String> {
    // Deliberately not caught. A specifier no template answers to used to be swallowed here
    // and turned into an empty set, which made the template's own parameters unknown
    // arguments -- so a typo in `--arg template=` reported `name` as the misspelling and
    // never mentioned the real one. The run cannot succeed either way, and the first thing
    // wrong is the one worth saying.
    val specifiers = requireValidSpecifiers(splitTemplateArg(raw))
    val table = declaredTemplatesOf(context.declaredEntries)
    val chosen = when (val target = resolveTemplateTarget(specifiers, table, context.architecture.allTemplateSets)) {
        // The set's parameters were found when the definition was evaluated, so no member is
        // run to learn them. A member's capture or parameter given straight to --arg is not a
        // name of the set, and is refused as an unknown argument.
        is TemplateTarget.Set -> return target.declaration.parameters.mapTo(linkedSetOf()) { it.name }
        is TemplateTarget.Templates -> target.chosen
    }
    requireNoConflicts(chosen, context.rawArgs)

    return templateParameterNamesOf(chosen, context.rawArgs)
}

// The --arg names the chosen templates take: their captures and their own parameters.
internal fun templateParameterNamesOf(chosen: List<DeclaredTemplate>, rawArgs: Map<String, String>): Set<String> {
    val names = linkedSetOf<String>()
    for (template in chosen) {
        val captureNames = captureNamesOf(template.entries)
        val declared = templateParameterNames(
            template.template,
            template.role.qualifiedName,
            rawArgs,
            captureNames,
            isPreview = false,
        )
        names += captureNames
        if (declared.isUnreliable) {
            // A value that decides a branch could not be read or was missing, so the names
            // above may belong to a branch the real run does not take: judging by them would
            // report a parameter of the real branch as unknown and never say what is wrong.
            // The render of the same values is certain to fail with the real cause, and it
            // touches no disk, so it is thrown here, before any processor runs.
            evaluateTemplate(
                template.template,
                template.role.qualifiedName,
                rawArgs,
                captureNames,
                isPreview = false,
            ) { missing, declaredAt, cause ->
                throw missingCaptureException(template.role, template.entries, missing, declaredAt, fileName = null, cause = cause)
            }
        }
        names += declared.declared
    }
    return names
}
