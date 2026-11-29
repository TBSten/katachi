package me.tbsten.katachi.test.konsist.declarations

/** A class header written many ways, each with the supertypes it lists. */
internal val HEADERS: List<Pair<String, List<String>>> = listOf(
    "class A : Base(), Other" to listOf("Base", "Other"),
    "class A<T : Comparable<T>>(val value: T) : Base<T>(), Other<T>" to listOf("Base<T>", "Other<T>"),
    "interface A : Base<String>, Other" to listOf("Base<String>", "Other"),
    "class A<T> : Base<T>()\n    where T : Any" to listOf("Base<T>"),
    "class A(val x: Int = 1)" to emptyList(),
    "class A(b: Base) : Base by b" to listOf("Base"),
    "class A :\n    Base(), // the base\n    Other" to listOf("Base", "Other"),
    // A `{` that is not the body's: in a string, a character, a comment, a default value or an argument.
    "class A(val s: String = \"{\") : Base()" to listOf("Base"),
    "class A(val c: Char = '{') : Base()" to listOf("Base"),
    "class A(val f: () -> Unit = { println(\"}\") }) : Base(), Other" to listOf("Base", "Other"),
    "class A : Base({ 1 }), Other" to listOf("Base", "Other"),
    "class A /* { */ : Base() // {" to listOf("Base"),
)

/** Bodies that hold what looks like a header, a `:` or a brace in every way a body can. */
internal val BODIES: List<String> = listOf(
    "{}",
    "{ val s = \"}\" }",
    "{ val s = \"{{\" }",
    "{ // class A : Wrong {\n}",
    "{ /* class A : Wrong { */ }",
    "{ val c = '{' }",
    "{ val raw = \"\"\" class A : Wrong { \"\"\" }",
    "{ val t = \"\${\"{\"}\" }",
    "{ class A : Wrong() { class A : Deeper } }",
    "{ companion object : Wrong { } }",
    "{ val x: Wrong = 1 }",
    "{ fun <T> f(x: T): Map<String, () -> Unit> = TODO() }",
    "{ val f = { x: Int -> if (x < 3) { 1 } else { 2 } } }",
    "{ // it's a comment\n }",
)
