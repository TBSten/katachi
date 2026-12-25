package me.tbsten.katachi.script.internal

import org.jetbrains.kotlin.K1Deprecation
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.config.CommonConfigurationKeys
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtPsiFactory
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

// The one place that reads Kotlin source for `lint` (KATACHI-486). The evaluated definition JSON keeps
// only the line a constraint was called on, so a constraint written inside a Role's braces cannot be told
// from one split out into `private fun RoleScope.x() = ktFileContent { }` there. The source can: this parses
// (PSI only, nothing is resolved or compiled) and walks the braces of each `"Name".role { }`.

/** A constraint call written directly inside a Role: its callee and the line it is on (1-based). */
internal class InlineConstraint(val call: String, val line: Int)

/** A `"Name".role { }` call: the name when it is a plain string, the line of the call, and the constraints inside its braces. */
internal class RoleCall(val name: String?, val line: Int, val inlineConstraints: List<InlineConstraint>)

/**
 * Constraint calls `lint` points at. Anything else (a helper of your own that takes a lambda) is not guessed at.
 *
 * The file-content calls of the format modules are spelled out because `lint` reads names, not types: a format
 * module that adds a call adds it here too.
 */
private val CONSTRAINT_CALLS = setOf(
    "fileConstraint",
    "konsist",
    "konture",
    "ktFileContent",
    "jsonFileContent",
    "jsonFileSchema",
    "yamlFileContent",
    "yamlFileSchema",
    "ymlFileContent",
    "ymlFileSchema",
    "xmlFileContent",
    "markdownFileContent",
    "mdFileContent",
)

/** A `katachiDefinition.entry / group / role / architectureTest(...)` call (KATACHI-491): which of the four it borrows and the line it is on (1-based). */
internal class DefinitionBorrow(val member: String, val line: Int)

/**
 * What `lint` reads out of one definition file: its Role calls, the roles of `katachiDefinition` it borrows one by one, and
 * the lines each `katachiDefinition(...)` call spans (its Roles and group are katachi's, not the user's to split or rename).
 */
internal class ParsedDefinition(val roleCalls: List<RoleCall>, val borrows: List<DefinitionBorrow>, val definitionCalls: List<IntRange> = emptyList())

/** The four roles `katachiDefinition.<member>(...)` borrows one at a time; `katachiDefinition(...)` itself declares all four. */
internal val BORROWED_DEFINITION_ROLES: List<String> = listOf("entry", "group", "role", "architectureTest")

/** Parses [text] as [fileName] and returns every Role call in it, in the order they appear. */
internal fun parseRoleCalls(fileName: String, text: String): List<RoleCall> =
    parseDefinitions(listOf(fileName to text)).single().roleCalls

/** Parses every (file name, text) of [files] in one go: starting the parser is the slow part, so it is started once. */
internal fun parseDefinitions(files: List<Pair<String, String>>): List<ParsedDefinition> = withPsiFactory { factory ->
    files.map { (fileName, text) ->
        val file = factory.createFile(fileName, text)
        val calls = file.collectDescendantsOfType<KtCallExpression>()
        ParsedDefinition(
            roleCalls = calls.filter { it.isRoleCall() }
                .map { call -> RoleCall(roleName(call), file.lineOf(call), inlineConstraintsOf(call, file)) },
            borrows = calls.mapNotNull { call -> call.borrowedMember()?.let { DefinitionBorrow(it, file.lineOf(call)) } },
            definitionCalls = calls.filter { it.isDefinitionCall() }.map { file.lineOf(it)..file.lineOf(it, end = true) },
        )
    }
}

/** `entry` of `katachiDefinition.entry(...)` (or `...katachiDefinition.entry(...)`); null for any other call. */
private fun KtCallExpression.borrowedMember(): String? {
    val member = calleeExpression?.text?.takeIf { it in BORROWED_DEFINITION_ROLES } ?: return null
    val qualified = parent as? KtDotQualifiedExpression ?: return null
    if (qualified.selectorExpression !== this) return null
    val receiver = qualified.receiverExpression.text
    return member.takeIf { receiver == "katachiDefinition" || receiver.endsWith(".katachiDefinition") }
}

/** `katachiDefinition(...)` itself (not `katachiDefinition.entry(...)` and the like): it declares four Roles and a group. */
private fun KtCallExpression.isDefinitionCall(): Boolean {
    if (calleeExpression?.text != "katachiDefinition") return false
    val qualified = parent as? KtDotQualifiedExpression ?: return true
    return qualified.selectorExpression === this
}

private fun KtCallExpression.isRoleCall(): Boolean {
    if (calleeExpression?.text != "role" || lambdaArguments.isEmpty()) return false
    // katachiDefinition.role(...) { } borrows a role rather than declaring one by name.
    if (borrowedMember() != null) return false
    val receiver = (parent as? KtDotQualifiedExpression)?.receiverExpression
    // "Name".role { } — a template or a name held in a variable is a Role too, but its line is what matches it.
    return receiver != null
}

private fun roleName(call: KtCallExpression): String? {
    val receiver = (call.parent as? KtDotQualifiedExpression)?.receiverExpression as? KtStringTemplateExpression ?: return null
    return receiver.entries.singleOrNull()?.text?.takeIf { !receiver.text.contains('$') }
}

/**
 * Constraint calls whose nearest enclosing Role is [role] and that are not inside a `layout { }` or in the
 * braces of another constraint (`konsist { "x".konsist { } }` is one constraint, the outer one).
 */
private fun inlineConstraintsOf(role: KtCallExpression, file: KtFile): List<InlineConstraint> =
    role.collectDescendantsOfType<KtCallExpression>().filter { call ->
        call !== role && call.calleeExpression?.text in CONSTRAINT_CALLS &&
            (call.lambdaArguments.isNotEmpty() || call.valueArguments.isNotEmpty()) &&
            call.ancestorsUntil(role).none { it.isRoleCall() || it.isCall("layout") || it.isConstraintCall() }
    }.map { InlineConstraint(it.calleeExpression!!.text, file.lineOf(it)) }
        .sortedBy { it.line }

private fun KtCallExpression.isCall(name: String) = calleeExpression?.text == name && lambdaArguments.isNotEmpty()

private fun KtCallExpression.isConstraintCall() =
    calleeExpression?.text in CONSTRAINT_CALLS && (lambdaArguments.isNotEmpty() || valueArguments.isNotEmpty())

private fun PsiElement.ancestorsUntil(stop: PsiElement): List<KtCallExpression> {
    val found = mutableListOf<KtCallExpression>()
    var e: PsiElement? = parent
    while (e != null && e !== stop) {
        if (e is KtCallExpression) found += e
        e = e.parent
    }
    return found
}

private fun KtFile.lineOf(element: PsiElement, end: Boolean = false): Int {
    val offset = if (end) element.textRange.endOffset else element.textOffset
    return text.substring(0, offset).count { it == '\n' } + 1
}

@OptIn(CompilerConfiguration.Internals::class, K1Deprecation::class)
private fun <T> withPsiFactory(block: (KtPsiFactory) -> T): T {
    val disposable = Disposer.newDisposable("katachi-lint-psi")
    try {
        val configuration = CompilerConfiguration().apply {
            put(CommonConfigurationKeys.MODULE_NAME, "katachi-lint")
            put(CommonConfigurationKeys.MESSAGE_COLLECTOR_KEY, MessageCollector.NONE)
        }
        val environment = KotlinCoreEnvironment.createForProduction(disposable, configuration, EnvironmentConfigFiles.JVM_CONFIG_FILES)
        return block(KtPsiFactory(environment.project, markGenerated = false))
    } finally {
        Disposer.dispose(disposable)
    }
}
