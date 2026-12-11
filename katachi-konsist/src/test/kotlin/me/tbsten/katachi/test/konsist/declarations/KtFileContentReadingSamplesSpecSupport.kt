package me.tbsten.katachi.test.konsist.declarations

// The ways a file may write types, supertypes, annotations and imports, for the reading property's files.

/** A type as some file writes it, and its canonical form: no white space, no package. */
internal class ReadType(val written: String, val canonical: String)

internal val READ_TYPES: List<ReadType> = listOf(
    ReadType("Int", "Int"),
    ReadType("kotlin.Int", "Int"),
    ReadType("String?", "String?"),
    ReadType("List<String>", "List<String>"),
    ReadType("kotlin.collections.List< kotlin.String >", "List<String>"),
    ReadType("Map<String, List<Int>>", "Map<String,List<Int>>"),
    ReadType("(String) -> Unit", "(String)->Unit"),
    ReadType("suspend (Int) -> String?", "suspend(Int)->String?"),
    ReadType("kotlinx.coroutines.flow.StateFlow<com.example.HomeUiState>", "StateFlow<HomeUiState>"),
    ReadType("Map.Entry<String, Int>", "Map.Entry<String,Int>"),
    ReadType("Array<out String>", "Array<outString>"),
)

/** Types written over several lines, or with a trailing comma: the same types as the canonical form says. */
internal val SPREAD_TYPES: List<ReadType> = listOf(
    ReadType("Map<\n    String,\n    Int\n>", "Map<String,Int>"),
    ReadType("Map<String, Int,>", "Map<String,Int>"),
    ReadType("(\n    String,\n    Int,\n) -> Unit", "(String,Int)->Unit"),
)

/**
 * A supertype as a class or an object writes it, the canonical form reading should give, and the
 * same without type arguments. The constructor call and a delegation (`by`) are not part of it.
 */
internal class ReadSupertype(val written: String, val canonical: String, val withoutArguments: String)

internal val CLASS_SUPERTYPES: List<ReadSupertype> = listOf(
    ReadSupertype("Base()", "Base", "Base"),
    ReadSupertype("com.example.Base()", "Base", "Base"),
    ReadSupertype("Base<Int>(1, \"a\")", "Base<Int>", "Base"),
    ReadSupertype("Repository<User>", "Repository<User>", "Repository"),
    ReadSupertype("com.example.Repository<com.example.User>", "Repository<User>", "Repository"),
    ReadSupertype("Handler by handler", "Handler", "Handler"),
    ReadSupertype("Callback by Callback.Noop", "Callback", "Callback"),
    ReadSupertype("Comparable<Item>", "Comparable<Item>", "Comparable"),
    ReadSupertype("Exception(\"Not found (404): {id}\")", "Exception", "Exception"),
    ReadSupertype("Base({ it > 0 })", "Base", "Base"),
    ReadSupertype("Base(count >= 0)", "Base", "Base"),
    ReadSupertype("Exception(\"Failed :( <\")", "Exception", "Exception"),
)

internal val INTERFACE_SUPERTYPES: List<ReadSupertype> = listOf(
    ReadSupertype("Base", "Base", "Base"),
    ReadSupertype("Repository<User>", "Repository<User>", "Repository"),
    ReadSupertype("com.example.Repository<com.example.User>", "Repository<User>", "Repository"),
    ReadSupertype("(String) -> Unit", "(String)->Unit", "(String)->Unit"),
    ReadSupertype("Comparable<Item>", "Comparable<Item>", "Comparable"),
)

/** An annotation as written (one line or several), its simple name, a full name it stands for, and whether only a property takes it. */
internal class ReadAnnotation(val text: String, val simpleName: String, val fullName: String, val propertyOnly: Boolean = false)

internal val READ_ANNOTATIONS: List<ReadAnnotation> = listOf(
    ReadAnnotation("@Keep", "Keep", "com.example.annotations.Keep"),
    ReadAnnotation("@Marked", "Marked", "com.example.annotations.Mark"),
    ReadAnnotation("@Composable", "Composable", "androidx.compose.runtime.Composable"),
    ReadAnnotation("@Suppress(\"unused\")", "Suppress", "kotlin.Suppress"),
    ReadAnnotation("@Suppress(\"a\", \"b\",)", "Suppress", "kotlin.Suppress"),
    ReadAnnotation("@com.example.annotations.Keep", "Keep", "com.example.annotations.Keep"),
    ReadAnnotation("@Description(\"class Fake : Base { (\")", "Description", "com.example.reading.Description"),
    ReadAnnotation("@Deprecated(\n    \"class Fake : Base (x)\",\n    level = DeprecationLevel.WARNING,\n)", "Deprecated", "kotlin.Deprecated"),
    ReadAnnotation("@get:JvmName(\"named\")", "JvmName", "kotlin.jvm.JvmName", propertyOnly = true),
)

/** The imports every file writes, in some order: the path the facts hold, and how the line writes it. */
internal val READ_IMPORTS: List<Pair<String, String>> = listOf(
    "com.example.annotations.Keep" to "com.example.annotations.Keep",
    "com.example.annotations.Mark" to "com.example.annotations.Mark as Marked",
    "androidx.compose.runtime.*" to "androidx.compose.runtime.*",
    "kotlinx.coroutines.flow.StateFlow" to "kotlinx.coroutines.flow.StateFlow",
    "com.example.Repository" to "com.example.Repository",
)

/** What may come before a declaration without being part of it. */
internal val LEADING_TRIVIA: List<String> = listOf(
    "/** A declaration. */",
    "/**\n * Holds class Fake : Base (and more).\n *\n * @param x the x\n */",
    "// note: class Fake : Base",
    "/* class Fake : Base { ( */",
    "",
)
