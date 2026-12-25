# Module katachi-konsist

Adds `konsist { }` to the katachi DSL: a constraint written with Konsist, evaluated as one more
constraint kind alongside katachi's own. Also adds `ktFileContent { }`, an allow list of what a
role's Kotlin files may hold.

Both are written on a role and cover the files its `layout { }` matched, so a rule never names
its files a second time. Neither runs by being declared: the test evaluates them when it passes
`FileConstraintCheck()`.

## Example 1: add the module, and evaluate the constraints in the test

```kts
// architecture-test/build.gradle.kts
dependencies {
    testImplementation("me.tbsten.katachi:katachi:<version>")
    testImplementation("me.tbsten.katachi:katachi-konsist:<version>")
}
```

```kt
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.assert

@OptIn(ExperimentalKatachiApi::class)
class ProjectArchitectureTest {
    @Test
    fun `the project matches its definition`() = projectArchitecture.assert(FileConstraintCheck())
}
```

With a plain `assert()`, every `konsist { }` and `ktFileContent { }` is reported as
`[UncheckedFileConstraint]` rather than passing quietly.

## Example 2: a rule about the declarations, written with Konsist

```kt
import com.lemonappdev.konsist.api.ext.list.withNameEndingWith
import me.tbsten.katachi.konsist.konsist

"UseCase".role {
    layout { "core/domain" / mainSourceSet / kotlin / "com/example/domain" / "*UseCase".ktFile() }
    "has an invoke function".konsist {
        classes().withNameEndingWith("UseCase")
            .must { klass -> klass.hasFunction { it.name == "invoke" } }
    }
}
```

## Example 3: the shape of a file, written as the file is written

```kt
import me.tbsten.katachi.konsist.declarations.ktFileContent

"UseCase".role {
    layout { "core/domain" / mainSourceSet / kotlin / "com/example/domain" / "*UseCase".ktFile() }
    ktFileContent {
        `package`("com.example.domain")
        `import`("javax.inject.**")

        required(`interface`, fileName) {
            required(operator, `fun`, "invoke")
        }
        required(`class`, "Default$fileName").superclass(fileName) {
            required(override, `fun`, "invoke")
            allow(private, anythingElse)
        }
    }
}
```

# Package me.tbsten.katachi.konsist

The `konsist { }` backend: declares a named constraint that runs a Konsist scope over the files
a role's `layout { }` covers. A block written without a name is named `konsist`, and a role holds
one constraint of each name.

Inside the block, `classes()`, `functions()`, `files` and the rest of Konsist's query vocabulary
answer for the covered files only. A query ends with `must { }`, `mustNot { }` or `mustBeEmpty()`
in place of Konsist's own `assertTrue { }`, so that every rejected declaration becomes one entry
of katachi's report.

## Example 1: one rule over everywhere the role lives

The name is a sentence about the rule. The report prints it next to the role.

```kt
import com.lemonappdev.konsist.api.ext.list.withNameEndingWith
import me.tbsten.katachi.konsist.konsist

"UseCase".role {
    layout { "core/domain" / "useCase" / "*UseCase".ktFile() }
    "has an invoke function".konsist {
        classes().withNameEndingWith("UseCase")
            .must { klass -> klass.hasFunction { it.name == "invoke" } }
    }
}
```

## Example 2: a rule for one directory of the role

Written inside a directory block of `layout { }`, a rule covers that directory and what lies below
it. `scope = FileConstraintRange.DirectOnly` leaves the directories below it out.

```kt
import me.tbsten.katachi.dsl.FileConstraintRange
import me.tbsten.katachi.konsist.konsist

"Util".role {
    layout {
        "util" {
            "does not use the KSP API".konsist(scope = FileConstraintRange.DirectOnly) {
                files.must { file -> file.imports.none { it.name.startsWith("com.google.devtools.ksp") } }
            }
            "*".ktFile()
            "ksp" { "*".ktFile() } // not covered
        }
    }
}
```

## Example 3: say why the rule exists, and how to fix a rejection

```kt
import me.tbsten.katachi.konsist.konsist

"is not usable from outside".konsist {
    classes().filter { it.hasPublicOrDefaultModifier }
        .mustBeEmpty(
            reason = "this layer is internal",
            howToFix = listOf("Make the class internal"),
        )
}
```

# Package me.tbsten.katachi.konsist.declarations

`ktFileContent { }`: what a role's Kotlin files may hold -- their package, their imports, the
declarations directly in them and the members of their classes -- written in the order and shape
of a Kotlin file, as an allow list. Nothing is allowed that no line allows. Checked by
`FileConstraintCheck()`, like `konsist { }`. Experimental (`@ExperimentalKatachiApi`): its shape
can still change between releases.

A line is `allow(...)` or `required(...)` followed by what a declaration is written with: its
modifiers, its kind and its name. `allow` lets a matching declaration be there; `required` also
reports a file that has none. The `{ }` after a class line is the allow list of its members.

## Example 1: the shape of a view model file

```kt
import me.tbsten.katachi.konsist.declarations.ktFileContent

"ViewModel".role {
    layout { "feature" / "*" / mainSourceSet / kotlin / "**" / "*ViewModel".ktFile() }
    ktFileContent {
        `package`("com.example.feature.**")

        `import`("kotlin.**")
        `import`("kotlinx.coroutines.**")
        `import`("androidx.**")
        `import`("com.example.domain.**")

        required(annotated("HiltViewModel"), public, `class`, fileName).superclass("ViewModel") {
            required(public, `val`, "uiState").type("StateFlow<${fileName.replace("ViewModel", "UiState")}>")
            allow(public, `fun`, "on*")().returns("Unit")
            allow(private, anythingElse)
        }
    }
}
```

`fileName` stands for the name of the file being checked, without `.kt`: in `HomeViewModel.kt`
the class has to be `HomeViewModel`, and `uiState` a `StateFlow<HomeUiState>`.

## Example 2: constrain one kind, and open up the rest

An empty `ktFileContent { }` rejects everything. To write a rule about the imports alone, open the
package and the declarations up.

```kt
import me.tbsten.katachi.konsist.declarations.ktFileContent

"Domain".role {
    layout { "core/domain" / "**" / "*".ktFile() }
    ktFileContent {
        `package`("**")
        `import`("kotlin.**")
        `import`("kotlinx.coroutines.**")
        `import`("com.example.domain.**")
        allow(anythingElse)
    }
}
```

## Example 3: name the block, to tell it apart in a report

```kt
import me.tbsten.katachi.konsist.declarations.ktFileContent

"ViewModel".role {
    layout { "feature" / "**" / "*ViewModel".ktFile() }
    "the shape of a view model".ktFileContent {
        `package`("**")
        `import`("**")
        allow(annotated("HiltViewModel"), public, `class`, fileName).superclass("ViewModel") {
            allow(anythingElse)
        }
    }
}
```

# Package me.tbsten.katachi.konsist.katachi

`katachiDefinition(...)`: a ready-made group that keeps the architecture test module itself in the
recommended shape -- the entry file with `val projectArchitecture`, the `<Name>Group.kt` files,
the `<Name>Role.kt` files and the test that asserts the definition -- with a `ktFileContent { }`
for each. Experimental (`@ExperimentalKatachiApi`).

## Example 1: the recommended shape

```kt
@file:OptIn(ExperimentalKatachiApi::class)

package com.example

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.konsist.katachi.katachiDefinition

val projectArchitecture: Architecture = architecture {
    katachiDefinition(rootPackage = "com.example")
    domainGroup()
}
```

## Example 2: change what one of the four roles allows, and cover one more file

```kt
katachiDefinition(
    rootPackage = "com.example",
    group = { content { `import`("com.example.shared.**") } },
) {
    "DefinitionSupport".role {
        layout { "architecture-test" / testSourceSet / kotlin / "com/example" / "Support".ktFile() }
    }
}
```
