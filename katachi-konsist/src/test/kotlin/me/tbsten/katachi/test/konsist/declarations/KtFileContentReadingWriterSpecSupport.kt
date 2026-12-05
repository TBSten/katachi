package me.tbsten.katachi.test.konsist.declarations

import kotlin.random.Random
import me.tbsten.katachi.test.pbt.chance
import me.tbsten.katachi.test.pbt.pick

/** Writes [case] out and says what reading it should give. */
internal fun readFileOf(case: ReadCase): ReadFile {
    val writer = ReadingWriter()
    val random = Random(case.header)
    if (random.chance(20)) writer.emit(0, "@file:Suppress(\"unused\")\n")
    if (random.chance(20)) writer.emit(0, "/* A file header that mentions class Fake : Base. */")
    val packageLine = writer.nextLine
    writer.emit(0, "package com.example.reading\n")
    val imports = READ_IMPORTS.shuffled(random).map { (path, written) ->
        if (random.chance(15)) writer.emit(0, random.pick(listOf("// a comment", "/* a block comment */")))
        val line = writer.nextLine
        writer.emit(0, "import $written")
        path to line
    }
    writer.emit(0, "")
    val declarations = case.declarations.map { seed -> writer.declaration(Random(seed), 0, GenPlacement.File, container = null, depth = 0) }
    return ReadFile(writer.text, "com.example.reading", packageLine, imports, declarations)
}

/** The lines of a file being written. */
internal class ReadingWriter {
    private val out = mutableListOf<String>()
    private var counter = 0

    val text: String get() = out.joinToString("\n", postfix = "\n")

    /** The line the next [emit] starts on. */
    val nextLine: Int get() = out.size + 1

    /** Writes [text], each of its lines indented by [indent] levels. */
    fun emit(indent: Int, text: String) {
        for (line in text.split('\n')) out += ktFileContentReadingWriterSpecSupportINDENT.repeat(indent) + line
    }

    fun number(): Int = counter++
}

/** Writes one declaration in a way [random] picks, and returns what reading it should give. */
internal fun ReadingWriter.declaration(
    random: Random,
    indent: Int,
    placement: GenPlacement,
    container: GenKind?,
    depth: Int,
    companion: Boolean = false,
): ExpectedFact {
    val kind = if (companion) GenKind.Object else random.pick(kindsAt(placement, depth))
    // A type's name comes first, so that a comment or an annotation in front of it can mention its own header,
    // which the reading has to look past.
    val unnamedCompanion = companion && random.chance(50)
    val typeName = if (!kind.isType) null else if (unnamedCompanion) "Companion" else typeName(random)
    val ownHeader = typeName?.let { if (unnamedCompanion) "companion object : Fake" else "${kind.keyword} $it : Fake" }
    val trivia = LEADING_TRIVIA + listOfNotNull(ownHeader?.let { "/** Was $it. */" }, ownHeader?.let { "// $it" })
    if (random.chance(40)) emit(indent, random.pick(trivia))
    val ownAnnotation = ownHeader?.let { ReadAnnotation("@Description(\"$it (\")", "Description", "com.example.reading.Description") }
    val annotations = (READ_ANNOTATIONS.filter { !it.propertyOnly || kind == GenKind.Val || kind == GenKind.Var } + listOfNotNull(ownAnnotation))
        .shuffled(random).take(if (random.chance(45)) random.nextInt(1, 3) else 0)
    val inlineAnnotations = annotations.none { '\n' in it.text } && random.chance(30)
    val startLine = nextLine
    if (!inlineAnnotations) {
        annotations.forEach { emit(indent, it.text) }
        if (annotations.isNotEmpty() && random.chance(15)) emit(indent, "// between the annotations and the declaration")
    }
    val prefix = if (inlineAnnotations) annotations.joinToString("") { it.text + " " } else ""
    val modifiers = modifiersOf(random, kind, placement, container) + listOfNotNull("companion".takeIf { companion })
    val head = DeclarationHead(prefix, modifiers.joinToString("") { "$it " })
    val fact = when (kind) {
        GenKind.Class, GenKind.Interface, GenKind.Object -> typeDeclaration(random, kind, head, indent, depth, typeName ?: "", unnamedCompanion)
        GenKind.Function -> function(random, head, indent, container, modifiers)
        GenKind.Val, GenKind.Var -> property(random, kind, head, indent, container, modifiers)
        GenKind.TypeAlias -> {
            val name = typeName(random)
            val (written, aliased) = random.pick(listOf(" = String" to "String", "<T> = (T) -> Unit" to "(T)->Unit", " = Map<String, List<Int>>" to "Map<String,List<Int>>"))
            emit(indent, head.text + "typealias $name" + written)
            plainFact(kind, name).copy(propertyType = aliased)
        }
    }
    return fact.copy(
        modifiers = modifiers.toSet(),
        annotations = annotations.map { it.simpleName to it.fullName },
        line = startLine,
    )
}

/** What a declaration writes before its keyword: annotations written on the same line, and its modifiers. */
internal class DeclarationHead(val annotations: String, val modifiers: String) {
    val text: String get() = annotations + modifiers
}

private fun kindsAt(placement: GenPlacement, depth: Int): List<GenKind> {
    val types = if (depth < 2) listOf(GenKind.Class, GenKind.Interface, GenKind.Object) else emptyList()
    val callables = listOf(GenKind.Function, GenKind.Val, GenKind.Var)
    return types + callables + if (placement == GenPlacement.File) listOf(GenKind.TypeAlias) else emptyList()
}

private fun modifiersOf(random: Random, kind: GenKind, placement: GenPlacement, container: GenKind?): List<String> {
    val member = placement == GenPlacement.ClassBody
    val written = mutableListOf<String>()
    val visibilities = if (member) listOf("public", "internal", "protected", "private") else listOf("public", "internal", "private")
    if (random.chance(40)) written += random.pick(visibilities)
    if (!member && random.chance(6)) written += random.pick(listOf("expect", "actual"))
    val inheritance = if (member && container != GenKind.Object && random.chance(30)) random.pick(listOf("override", "open", "abstract")) else null
    when (kind) {
        GenKind.Class -> {
            val classModifiers = listOf("data", "sealed", "enum", "value", "annotation", "abstract", "open") +
                if (member) listOf("inner") else emptyList()
            if (random.chance(40)) written += random.pick(classModifiers)
        }
        GenKind.Interface -> if (random.chance(30)) written += random.pick(listOf("sealed", "fun"))
        GenKind.Object -> if (random.chance(20)) written += "data"
        GenKind.Function -> {
            inheritance?.let { written += it }
            listOf("suspend" to 20, "inline" to 10, "operator" to 8, "infix" to 5, "tailrec" to 5).forEach { (keyword, percent) ->
                if (random.chance(percent)) written += keyword
            }
        }
        GenKind.Val -> if (inheritance != null) written += inheritance else if (random.chance(15)) written += "const"
        GenKind.Var -> if (inheritance != null) written += inheritance else if (random.chance(20)) written += "lateinit"
        GenKind.TypeAlias -> Unit
    }
    // Kotlin reads modifiers in any order -- but `fun interface`, whose `fun` read anywhere else starts a function.
    return if (random.chance(20)) written.shuffled(random).sortedBy { it == "fun" } else written
}

/** A name for a class, an interface, an object or a typealias: now and then in backticks, which the facts leave out. */
internal fun ReadingWriter.typeName(random: Random): String = random.pick(listOf("Widget", "Gadget", "Store", "Panel")) + number()

/** The name a function or a property is read as, and how it is written. */
internal fun ReadingWriter.callableName(random: Random): Pair<String, String> {
    val name = random.pick(listOf("load", "count", "items", "render")) + number()
    return when (random.nextInt(10)) {
        0 -> "$name data".let { it to "`$it`" }
        1 -> name to "`$name`"
        else -> name to name
    }
}

/** A fact with nothing but its kind and name: the rest filled in by whoever made it. */
internal fun plainFact(kind: GenKind, name: String): ExpectedFact = ExpectedFact(
    kind = kind,
    name = name,
    modifiers = emptySet(),
    annotations = emptyList(),
    supertypes = emptyList(),
    propertyType = null,
    parameters = null,
    returnType = null,
    returnTypeWritten = false,
    line = 0,
    members = null,
)
