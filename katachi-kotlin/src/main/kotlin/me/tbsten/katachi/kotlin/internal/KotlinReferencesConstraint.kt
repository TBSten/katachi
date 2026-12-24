package me.tbsten.katachi.kotlin.internal

import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintSubject
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.kotlin.KatachiKotlinEngineMissingException
import me.tbsten.katachi.kotlin.KatachiKotlinReferencesNoRuleException
import me.tbsten.katachi.kotlin.KatachiKotlinReferencesUnknownRoleException
import me.tbsten.katachi.kotlin.KotlinReferenceReach
import me.tbsten.katachi.kotlin.KotlinReferencesScope
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngine
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineLoader
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineSession
import me.tbsten.katachi.kotlin.engine.internal.KotlinEngineSessionRequest
import me.tbsten.katachi.kotlin.engine.internal.KotlinReferenceDepth
import me.tbsten.katachi.kotlin.engine.internal.KotlinReferenceFacts
import java.io.File

internal class KotlinReferencesConstraint(
    private val reach: KotlinReferenceReach,
    private val block: KotlinReferencesScope.() -> Unit,
) : FileConstraint {
    override fun evaluate(subject: FileConstraintSubject): List<FileConstraintFailure> {
        val rule = ruleOf(subject)
        val files = subject.files.filter { it.endsWith(KOTLIN_FILE) }
        if (files.isEmpty()) return emptyList()
        val engine = KotlinEngineLoader.shared()
            ?: throw KatachiKotlinEngineMissingException(role = subject.role.qualifiedName, declaredAt = subject.declaredAt)
        val project = subject.memo(ProjectKotlinKey, ProjectKotlin::class) { ProjectKotlin.of(subject, engine) }
        val depth = when (reach) {
            KotlinReferenceReach.Signatures -> KotlinReferenceDepth.Signatures
            KotlinReferenceReach.Bodies -> KotlinReferenceDepth.Bodies
        }
        return files.flatMap { file ->
            project.referencesOf(file, depth).mapNotNull { reference -> failureOf(subject, rule, project, file, reference) }
        }
    }

    private fun ruleOf(subject: FileConstraintSubject): KotlinReferencesScope {
        val rule = KotlinReferencesScope().apply(block)
        val role = subject.role.qualifiedName
        if (rule.denied.isEmpty() && rule.allowed == null) {
            throw KatachiKotlinReferencesNoRuleException(role = role, declaredAt = subject.declaredAt)
        }
        val known = subject.projectFilesByRole.keys.map { it.qualifiedName }
        val unknown = (rule.denied + rule.allowed.orEmpty()).filterNot { it in known }
        if (unknown.isNotEmpty()) {
            throw KatachiKotlinReferencesUnknownRoleException(role = role, unknown = unknown, known = known, declaredAt = subject.declaredAt)
        }
        return rule
    }

    private fun failureOf(
        subject: FileConstraintSubject,
        rule: KotlinReferencesScope,
        project: ProjectKotlin,
        file: String,
        reference: KotlinReferenceFacts,
    ): FileConstraintFailure? {
        val target = reference.targetFile?.let(project::relative) ?: return null
        val owners = project.rolesOf(target)
        if (owners.isEmpty() || subject.role in owners) return null
        val ownerNames = owners.map { it.qualifiedName }
        val denied = ownerNames.firstOrNull { it in rule.denied }
        val allowed = rule.allowed
        val outside = allowed != null && ownerNames.none { it in allowed }
        if (denied == null && !outside) return null
        return FileConstraintFailure(
            file = file,
            declaration = reference.targetName,
            line = reference.line,
            reasons = listOf(
                "Refers to" to "${reference.targetName} (written `${reference.text}`), declared in $target",
                "Which is" to "role ${ownerNames.joinToString()}",
                if (denied != null) "Prohibited by" to "deny(\"$denied\")" else "Not among" to "allowOnly(${allowed.orEmpty().joinToString { "\"$it\"" }})",
            ),
            howToFix = listOf(
                "Remove the reference, or depend on a declaration of a role this one may refer to",
                "If it is fine here, change the rule at ${subject.declaredAt}",
            ),
            ruleDeclaredAt = subject.declaredAt,
        )
    }
}

private const val KOTLIN_FILE: String = ".kt"

private object ProjectKotlinKey

// One per run: every `kotlinReferences { }` of a run reads the same files, and resolving them is what costs.
internal class ProjectKotlin private constructor(
    private val root: String,
    private val session: KotlinEngineSession,
    filesByRole: Map<Role, List<String>>,
) {
    private val rolesByFile: Map<String, List<Role>> = buildMap<String, MutableList<Role>> {
        for ((role, files) in filesByRole) for (file in files) getOrPut(file) { ArrayList() } += role
    }

    fun rolesOf(file: String): List<Role> = rolesByFile[file].orEmpty()

    fun referencesOf(file: String, depth: KotlinReferenceDepth): List<KotlinReferenceFacts> = session.referencesOf("$root/$file", depth)

    fun relative(absolute: String): String? = absolute.removePrefix("$root/").takeIf { it != absolute }

    companion object {
        fun of(subject: FileConstraintSubject, engine: KotlinEngine): ProjectKotlin {
            val root = subject.projectRoot.trimEnd('/')
            val sources = subject.projectFiles.filter { it.endsWith(KOTLIN_FILE) }.map { "$root/$it" }
            return ProjectKotlin(root, KotlinSessions.over(engine, sources), subject.projectFilesByRole)
        }
    }
}

// A run has no end the constraint is told about, so the session of the last run stays open until another project, or
// another state of the same one, is asked for.
private object KotlinSessions {
    private var current: Pair<String, KotlinEngineSession>? = null

    @Synchronized
    fun over(engine: KotlinEngine, sources: List<String>): KotlinEngineSession {
        val stamp = sources.joinToString("\n") { path -> File(path).let { "$path ${it.lastModified()} ${it.length()}" } }
        current?.let { (openedFor, session) ->
            if (openedFor == stamp) return session
            session.close()
        }
        // No library is named: a rule between roles follows names from one source file to another, which the sources alone resolve.
        val request = KotlinEngineSessionRequest(sourceFiles = sources, classpath = emptyList(), jdkHome = System.getProperty("java.home"))
        return engine.openSession(request).also { current = stamp to it }
    }
}
