package me.tbsten.katachi.test.dsl

import me.tbsten.katachi.dsl.internal.Glob

// The hand-written rows of the glob conformance fixture that GlobConformanceFixtureSpec writes.

/** Patterns and paths written by hand, one group per rule of the grammar. */
internal val HAND_WRITTEN_GLOB_CASES: List<Pair<String, List<String>>> = listOf(
    "build.gradle.kts" to listOf("build.gradle.kts", "build_gradle_kts", "app/build.gradle.kts", "build.gradle.kt"),
    "*.kt" to listOf("Foo.kt", "a/Foo.kt", ".kt", "Foo.kts", "x.kt"),
    "*UseCase.kt" to listOf("GetUserUseCase.kt", "UseCase.kt", "useCase/GetUserUseCase.kt", "GetUserUseCase.kts"),
    "Pre*Post" to listOf("PreXPost", "PrePost", "PreX/Post", "PreXYZPost"),
    "*.*" to listOf("a.b", "ab", ".b", "a.", "a.b.c"),
    "src/*/Foo.kt" to listOf("src/main/Foo.kt", "src/Foo.kt", "src/a/b/Foo.kt", "src/main/Foo.kts"),
    "src/*/*" to listOf("src/a/b", "src/a", "src/a/b/c"),
    "**" to listOf("a", "a/b/c.kt", "build.gradle.kts"),
    "src/**" to listOf("src", "src/a", "src/a/b/c", "srcx", "other/a"),
    "src/**/Foo.kt" to listOf("src/Foo.kt", "src/a/Foo.kt", "src/a/b/c/Foo.kt", "Foo.kt", "src/a/Bar.kt"),
    "**/build.gradle.kts" to listOf("build.gradle.kts", "core/data/build.gradle.kts", "core/data/build.gradle.kt"),
    "**/useCase/*UseCase.kt" to listOf("useCase/GetUseCase.kt", "a/b/useCase/GetUseCase.kt", "a/useCase/x/GetUseCase.kt"),
    "a/**/b/**/c" to listOf("a/b/c", "a/x/b/y/c", "a/b/x/y/c", "a/c", "a/x/y/c"),
    "core/*/src/main/kotlin/**/useCase" to listOf(
        "core/domain/src/main/kotlin/useCase",
        "core/domain/src/main/kotlin/com/example/useCase",
        "core/src/main/kotlin/useCase",
    ),
    "\\*.kt" to listOf("*.kt", "Foo.kt"),
    "a\\,b.kt" to listOf("a,b.kt", "ab.kt"),
    "a,b.kt" to listOf("a,b.kt", "a.kt"),
    "\\{x\\}" to listOf("{x}", "x"),
    "\\[x\\]" to listOf("[x]", "x"),
    "\\?" to listOf("?", "a"),
    "a\\\\b" to listOf("a\\b", "ab"),
    "a.b" to listOf("a.b", "axb"),
    "a+b(c)" to listOf("a+b(c)", "aab(c)"),
    "\$x^" to listOf("\$x^", "x"),
    "ドメイン/*.kt" to listOf("ドメイン/ユースケース.kt", "domain/ユースケース.kt"),
    ":feature:*" to listOf(":feature:home", ":feature"),
    "/src/*" to listOf("/src/a", "src/a"),
    "Src/*.kt" to listOf("src/A.kt", "Src/A.kt"),
    // Cases the IDE plugin's first, hand-written conformance file held (deleted once the generated one had them).
    "src/**/Foo.kt" to listOf("src/a/b/Foo.kt"),
    "**/Foo.kt" to listOf("Foo.kt", "a/b/Foo.kt", "a/b/Bar.kt"),
    "a/**/b/**/c" to listOf("a/x/b/y/z/c", "a/x/c"),
    "**/assets" to listOf("a/b/assets", "assets"),
    "a\\*b.kt" to listOf("a*b.kt", "aXb.kt"),
    "x\\\\y" to listOf("x\\y"),
    "a\\,b" to listOf("a,b"),
    "a\\{b\\}" to listOf("a{b}"),
    "a\\?b" to listOf("a?b"),
    "a\\[b\\]" to listOf("a[b]"),
    "a.b+c(d)^\$|e" to listOf("a.b+c(d)^\$|e"),
    "a.b" to listOf("aXb"),
    "日本語/*.kt" to listOf("日本語/あ.kt"),
    "Foo*Bar*.kt" to listOf("FooXBarY.kt", "FooBar.kt"),
    "core/*/src/**/useCase/*UseCase.kt" to listOf(
        "core/domain/src/main/kotlin/com/example/useCase/GetUserUseCase.kt",
        "core/domain/src/useCase/GetUserUseCase.kt",
        "core/src/useCase/GetUserUseCase.kt",
    ),
    // TODO: `a/**/**` does not match `a` although `a/**` does (the second `**` inherits the first one's
    //  separator). Nobody needs two `**` in a row; the row pins what Glob answers so the plugin's port follows it.
    "a/**/**" to listOf("a", "a/b", "a/b/c"),
    "**/**" to listOf("a"),
    // `*` may match nothing inside a level; a whole level never does.
    "app_icon*.xml" to listOf("app_icon.xml", "app_icon_dark.xml", "app_icon/x.xml", "app_ico.xml"),
    "DropShadow*" to listOf("DropShadow", "DropShadow.kt", "dropShadow"),
    "feature/*" to listOf("feature/home", "feature", "feature/home/impl"),
    // `?` is one character other than the separator and is never a value.
    "Foo?.kt" to listOf("FooA.kt", "Foo.kt", "FooAB.kt", "Foo/.kt"),
    "*?.kt" to listOf("AB.kt", "A.kt", ".kt"),
    // `[...]`: lists, ranges, negation, a `-` at either end, and members that are only literal.
    "[abc].kt" to listOf("a.kt", "d.kt", "ab.kt"),
    "[a-c]x" to listOf("bx", "dx", "Bx"),
    "[!a]x" to listOf("bx", "ax", "/x"),
    "[^a]x" to listOf("bx", "ax"),
    "a[!x]b" to listOf("a/b", "aYb"),
    "[-a].kt" to listOf("-.kt", "a.kt", "b.kt"),
    "[a-].kt" to listOf("-.kt", "a.kt", "b.kt"),
    "[*?{].kt" to listOf("*.kt", "?.kt", "{.kt", "a.kt"),
    "[\\]a].kt" to listOf("].kt", "a.kt"),
    "[a!^]x" to listOf("!x", "^x", "bx"),
    // `{...}`: alternatives, an empty one, wildcards inside (not values), and a `,` outside.
    "*.{kt,kts}" to listOf("Foo.kt", "build.kts", "Foo.java", "Foo.kt/x"),
    "build.gradle{,.kts}" to listOf("build.gradle", "build.gradle.kts", "build.gradle.x"),
    "*{Screen,*Route}" to listOf("HomeScreen", "HomeFooRoute", "Home"),
    "{a?,[xy]z}.kt" to listOf("ab.kt", "xz.kt", "az.kt", "bz.kt"),
    "src/{main,test}/kotlin/*.kt" to listOf("src/main/kotlin/A.kt", "src/test/kotlin/A.kt", "src/debug/kotlin/A.kt"),
    "{*}.kt" to listOf("a.kt", "a/b.kt"),
    // The same syntax on a module path.
    ":feature:{home,settings}" to listOf(":feature:home", ":feature:other"),
    ":core:[a-d]*" to listOf(":core:data", ":core:ui"),
)

/** Patterns katachi refuses to compile. */
internal val REFUSED_GLOBS: List<String> = listOf(
    "", "a//b", "/", "a/", "//", "*/", "a]", "a}",
    "a**b", "**a", "a**", "src/***", "a\\", "\\a.kt", "a\\-b", "a\\/b",
    "a[bc", "a{b,c", "a[", "a{", "[]", "[!]", "[^]", "[z-a]", "[a/b]", "{}", "{a,{b}}", "{**}", "{a/b,c}",
    "{a,b", "a/{x", "{a[b}", "[a{]b}",
)
