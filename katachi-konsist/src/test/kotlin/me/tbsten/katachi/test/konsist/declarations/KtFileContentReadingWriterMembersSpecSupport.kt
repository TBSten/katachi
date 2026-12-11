package me.tbsten.katachi.test.konsist.declarations

import kotlin.random.Random
import me.tbsten.katachi.test.pbt.chance
import me.tbsten.katachi.test.pbt.pick
import me.tbsten.katachi.test.pbt.pickOrNull

/*
 * Writing a file for the reading property, line by line, so that each declaration knows the line it
 * starts on: its first annotation, else its `context(...)`, else its first modifier or keyword.
 */

internal const val ktFileContentReadingWriterSpecSupportINDENT: String = "    "

internal fun ReadingWriter.function(random: Random, head: DeclarationHead, indent: Int, container: GenKind?, modifiers: List<String>): ExpectedFact {
    val (name, written) = callableName(random)
    val context = "context(logger: Logger) ".takeIf { random.chance(15) }.orEmpty()
    val typeParameters = random.pick(listOf("", "", "", "<T : Any> ", "<T, R : Comparable<R>,> "))
    val receiver = random.pick(listOf("", "", "", "String.", "List<Int>."))
    val parameters = List(random.nextInt(0, 4)) { parameterOf(random, it) }
    val multiLine = parameters.isNotEmpty() && random.chance(30)
    val parameterList = if (multiLine) {
        parameters.joinToString(",\n", "(\n", (if (random.chance(50)) "," else "") + "\n)") { ktFileContentReadingWriterSpecSupportINDENT + it.first }
    } else {
        parameters.joinToString(", ", "(", if (parameters.isNotEmpty() && random.chance(15)) ",)" else ")") { it.first }
    }
    val returnType = random.pickOrNull(READ_TYPES + SPREAD_TYPES).takeIf { random.chance(50) }
    val noBody = modifiers.any { it == "abstract" || it == "expect" } || (container == GenKind.Interface && random.chance(40))
    val expression = !noBody && random.chance(35)
    val body = when {
        noBody -> ""
        expression -> " = TODO()"
        else -> random.pick(listOf(" {}", " {\n    val local = 1\n    fun localFunction() {}\n    class LocalClass\n}", " {\n    println(\"(\")\n}"))
    }
    // context(...) goes before the modifiers, on the declaration's first line or on a line of its own.
    val contextOnItsOwnLine = context.isNotEmpty() && random.chance(50)
    if (contextOnItsOwnLine) emit(indent, head.annotations + context.trim())
    val start = if (contextOnItsOwnLine) head.modifiers else head.annotations + context + head.modifiers
    emit(indent, "${start}fun $typeParameters$receiver$written$parameterList" + returnType?.let { ": ${it.written}" }.orEmpty() + body)
    return plainFact(GenKind.Function, name).copy(
        parameters = parameters.map { it.second },
        returnType = returnType?.canonical ?: if (expression) null else "Unit",
        returnTypeWritten = returnType != null,
    )
}

/** One parameter as written, and its name and the canonical form of its type as the facts hold them. */
internal fun parameterOf(random: Random, index: Int): Pair<String, String> {
    val type = random.pick(READ_TYPES + SPREAD_TYPES.takeIf { random.chance(20) }.orEmpty())
    val annotation = "@Suppress(\"x\") ".takeIf { random.chance(15) }.orEmpty()
    val vararg = "vararg ".takeIf { random.chance(10) }.orEmpty()
    val default = random.pick(listOf("", "", " = TODO()", " = error(\"(\")"))
    // A name in backticks is read without them, as a declaration's name is.
    val written = if (random.chance(15)) "`p$index`" else "p$index"
    return "$annotation$vararg$written: ${type.written}$default" to "p$index: ${type.canonical}"
}

internal fun ReadingWriter.property(
    random: Random,
    kind: GenKind,
    head: DeclarationHead,
    indent: Int,
    container: GenKind?,
    modifiers: List<String>,
): ExpectedFact {
    val (name, written) = callableName(random)
    val noInitializer = modifiers.any { it == "lateinit" || it == "abstract" || it == "expect" } ||
        (container == GenKind.Interface && random.chance(50))
    val receiver = if (!noInitializer && "const" !in modifiers && random.chance(10)) "String." else ""
    val type = random.pickOrNull(READ_TYPES + SPREAD_TYPES).takeIf { noInitializer || random.chance(60) }
    val context = "context(logger: Logger) ".takeIf { receiver.isNotEmpty() && random.chance(50) }.orEmpty()
    val initializer = when {
        noInitializer -> ""
        receiver.isNotEmpty() -> "\n    get() = TODO()"
        "const" in modifiers -> " = 1"
        else -> random.pick(
            listOf(
                " = 1",
                " = \"class Fake : Base { (\"",
                " = \"\"\"\n    class Fake : Base {\n    (unbalanced\n\"\"\".trimIndent()",
                " = $$\"\"\"{\"name\": \"$\$name\", \"cost\": \"$9\"}\"\"\"",
                " = object : Runnable {\n    override fun run() {}\n}",
                " by lazy { TODO() }",
                "\n    get() = TODO()",
            ),
        )
    }
    val setter = "\n    private set".takeIf { kind == GenKind.Var && initializer.startsWith(" =") && random.chance(20) }.orEmpty()
    val typed = type?.let { ": ${it.written}" }.orEmpty()
    emit(indent, head.annotations + context + head.modifiers + "${kind.keyword} $receiver$written$typed$initializer$setter")
    return plainFact(kind, name).copy(propertyType = type?.canonical)
}
