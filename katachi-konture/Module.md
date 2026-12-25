# Module katachi-konture

Adds `konture { }` to the katachi DSL: a constraint written with Konture's `files { } / classes { } /
functions { } / properties { }` rules, evaluated as one more constraint kind alongside katachi's own.

Needs Kotlin 2.3 or later, one step above katachi's own floor of 2.2: Konture 1.0.1, which this module
brings in as an `api` dependency, is compiled with Kotlin 2.4 metadata, and a Kotlin 2.2 compiler reads
metadata up to 2.3 only. On 2.2 the test module fails to compile with "Module was compiled with an
incompatible version of Kotlin" naming the Konture jar.

It cannot share a test module with `katachi-konsist`: Konsist and Konture need different versions of
kotlin-compiler-embeddable. Write `konture { }` and `konsist { }` in different test modules.

## Example 1: add the module, and evaluate the constraints in the test

```kts
// architecture-test/build.gradle.kts
dependencies {
    testImplementation("me.tbsten.katachi:katachi:<version>")
    testImplementation("me.tbsten.katachi:katachi-konture:<version>")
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

With a plain `assert()`, every `konture { }` is reported as `[UncheckedFileConstraint]` rather than
passing quietly.

## Example 2: keep a role away from a package

The rule covers the files the role's `layout { }` matched, so it does not say where they are again.

```kt
import me.tbsten.katachi.konture.konture

"ViewModel".role {
    layout {
        "feature" / "*" / "commonMain".sourceSet / kotlin / "com/example/feature" / "*" / "*ViewModel".ktFile()
    }
    "does not depend on Compose".konture {
        classes { should() notDependOnPackages "androidx.compose.." }
    }
}
```

# Package me.tbsten.katachi.konture

The `konture { }` backend: declares a named constraint that runs Konture's rules over the files
a role's `layout { }` covers, without Konture's Gradle plugin or `layout_v2.json`. A block written
without a name is named `konture`, and a role holds one constraint of each name.

Inside `files { }`, `classes { }`, `functions { }` and `properties { }` the vocabulary is Konture's
own, unchanged: `that()` narrows what a rule is about, and `should()` says what has to hold.
Konture's module graph rules (`modules { }`, `layeredArchitecture { }`, `noCycles()`) are not part
of it: they need Gradle's build graph, which a layout does not describe.

## Example 1: one rule over everywhere the role lives

The name is a sentence about the rule. The report prints it next to the role.

```kt
import me.tbsten.katachi.konture.konture

"ViewModel".role {
    layout { "feature" / "*" / mainSourceSet / kotlin / "**" / "*ViewModel".ktFile() }
    "does not depend on Compose".konture {
        classes { should() notDependOnPackages "androidx.compose.." }
    }
}
```

## Example 2: several rules of several kinds in one block

```kt
import me.tbsten.katachi.konture.konture

"UseCase".role {
    layout { "core/domain" / mainSourceSet / kotlin / "com/example/domain" / "*UseCase".ktFile() }
    "is a plain public class with a public invoke".konture {
        files { should() nameEndsWith "UseCase.kt" }
        classes { that() nameEndsWith "UseCase"; should().bePublic() }
        functions { that() haveName "invoke"; should().bePublic() }
        properties { should().beVal() }
    }
}
```

A rule whose `that()` selects nothing is refused rather than passing. Write Konture's `allowEmpty()`
in a rule that may select nothing.

## Example 3: a rule for one directory of the role

Written inside a directory block of `layout { }`, a rule covers that directory and what lies below
it. `scope = FileConstraintRange.DirectOnly` leaves the directories below it out.

```kt
import me.tbsten.katachi.dsl.FileConstraintRange
import me.tbsten.katachi.konture.konture

"Util".role {
    layout {
        "util" {
            "does not use the KSP API".konture(scope = FileConstraintRange.DirectOnly) {
                classes { should() notDependOnPackages "com.google.devtools.ksp.." }
            }
            "*".ktFile()
            "ksp" { "*".ktFile() } // not covered
        }
    }
}
```
