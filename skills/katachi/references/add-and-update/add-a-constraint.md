# Add a rule the team wants enforced

Placement says where a file is. Many conventions are about what is inside it: "a ViewModel does not import `android.*`", "a repository implementation is `internal`", "a feature module does not depend on another feature". These are constraints on contents.

The two examples below cover most requests. Read https://tbsten.github.io/katachi/guides/kt-file-content.md before you write a declaration rule (what a file may declare, modifiers, members, supertypes); an import rule needs no more than what is here. https://tbsten.github.io/katachi/guides/kt-file-content/kotlin-mapping.md lists Kotlin code next to the line that accepts it: `grep` it for the construct you need. Signatures: https://tbsten.github.io/katachi/api-docs/katachi-konsist/llms.txt for `ktFileContent { }`, https://tbsten.github.io/katachi/api-docs/katachi/llms.txt for `fileConstraint` and the Gradle hooks.

## Where the rule goes

| The rule is about | Write it as |
|---|---|
| What a Kotlin file of one Role may declare or import | `ktFileContent { }` in a function the Role calls (from `katachi-konsist`) |
| A build file (`build.gradle.kts`, settings, the version catalog) | `fileConstraint("…") { subject -> … }` in a `gradle { }` hook: `buildScript { }`, `settingsScript { }`, `versionCatalog { }` |
| What a JSON, YAML, XML or Markdown file of one Role holds (keys and the types of their values, elements and attributes, front matter, headings and links) | `jsonFileContent { }`, `yamlFileContent { }`, `xmlFileContent { }` or `markdownFileContent { }` in a function the Role calls (from `katachi-json`, `katachi-yaml`, `katachi-xml`, `katachi-markdown`) |
| A JSON or YAML file that already has a JSON Schema | `jsonFileSchema("…")` or `yamlFileSchema("…")` in a function the Role calls: a URL, a path from the project root, or a `JsonElement` |
| Any other file's contents, or what the blocks above cannot say | `fileConstraint("…") { subject -> … }` in a function the Role calls |
| Something of a Kotlin file `ktFileContent { }` has no line for ("a route never returns a core model", whatever the model is called) | `"…".konsist { … }` in a function the Role calls (example below) |
| Files of two Roles at once ("every `*Screen` has a matching `*ViewModel`") | Not a Role's constraint: an ordinary Konsist / Konture `@Test` in the verification module, next to the `architecture-test` one, where its scope is plain to see |

## What a Kotlin file may import or declare

Write the constraint as a function the Role calls, not inside the Role's braces, however short it is. It goes under the Role in the same file, `private`, not `inline`, named `<role>FileContent()` (`<role>FileSchema()` for a schema, `<role><Rule>Constraint()` for a `fileConstraint`). Give the constraint a name that says the rule: a violation then prints it, not just `ktFileContent`.

```kt
@file:OptIn(ExperimentalKatachiApi::class)  // a file that had no constraint yet gets this line and the imports too

package com.example.test.architecture.ui

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.konsist.declarations.ktFileContent

fun DeclarationContainerScope.viewModel() = "ViewModel".role {
  layout { /* … */ }

  viewModelFileContent()
}

private fun RoleScope.viewModelFileContent() = "a ViewModel does not use the Android framework".ktFileContent {
  `package`("**")
  fileAnnotation("*")
  `import`("**")
  not.`import`("android.**")
  allow(anythingElse)
}
```

**`ktFileContent { }` rejects whatever no line allows**: the package, every import, every `@file:` annotation (`@file:Suppress`, `@file:OptIn`) and every top-level declaration. So the block above has one line that forbids and four that keep the rest open. Which of the two shapes to write follows from what the team said:

| The team says | Shape |
|---|---|
| "must not import X" | As above: `` `import`("**") `` and one `` not.`import`("X.**") `` per X (one pattern in each; `.except("X.y.**")` for an exception). Nothing else changes for the Role. **Do not add rules nobody asked for**, such as an allow-list of libraries: it fails the day somebody uses a new one |
| "may import only A and B" (libraries included) | List what is allowed (`` `import`("com.example.model.**") ``) in place of `` `import`("**") `` and `` not.`import` ``. **Keep the lines for `` `package` ``, `fileAnnotation("*")` and `allow(anythingElse)`**: without one of them the next file with a `@file:Suppress` fails for a rule nobody made. What is forbidden needs no line of its own then, also when the request says both ("only A and B, and never X"). Only written `import` lines count, so `kotlin.**` is needed only if a file imports from it (`kotlin.time.Duration`), and a library only if the files use it now; do not list one "to be safe". A word like "repository" is what the project means by it: the `*Repository` names, not their package, when the rest of that package may be used. Say in one line how you read it, and tell the user that a new library needs a line here |
| "of our own code, only A" (a layer rule: "depends on models and ports only"), and nothing is said about libraries | `` `import`("**") `` stays, with one line that closes the project's own packages: `` not.`import`("com.example.**").except("com.example.model.**", "com.example.port.**") ``. A new library needs no line then. When the request leaves open which of this row and the one above is meant, take one, and say which in the final message |
| "one public class named like the file", "is `internal`" | Declaration lines instead of `allow(anythingElse)`: ``required(`class`, fileName) { allow(anythingElse) }``. In place of: kept beside it, a top-level `allow(anythingElse)` lets any second class in, and the rule never fires on one. Without the `{ }` the class may have no member at all. Modifiers are exact: this line rejects a `data class` (`data.optional()` accepts both). `internal` goes in front the same way: ``required(internal, `class`, fileName) { … }`` |

In a pattern `*` is any text within one level (`com.example.data.*Repository` works, and leaves out `*RepositoryImpl`) and `**` is any number of levels. The rule sees `import` lines only, as they are written: `import com.example.data.*` is not caught by a `not.` line about `com.example.data.*Repository` (deny the package where that matters; an allow-list does reject it), and a class used by its fully qualified name, without an import, passes.

Two Roles with the same rule each get their own `private` copy of the function: with `katachiDefinition()` a `*Group.kt` holds no second public function.

**Kotlin Multiplatform**: for a file with `expect` declarations, `allow(expect, anythingElse)` and `actualsIn("androidMain", "iosMain")` require an `actual` in each of these source sets.

A Role has at most one `ktFileContent { }` (a second one raises an error): several rules about its Kotlin files are lines of the same block, and the name covers them all.

**What a declaration returns or uses, whatever its name,** is a `konsist { }` constraint (`import me.tbsten.katachi.konsist.konsist`), a name and a condition on the files the Role covers. `classes()`, `interfaces()`, `functions()` and `files` can be asked with `must { }` and `mustNot { }`:

```kt
private fun RoleScope.routeReturnTypeConstraint() = "a route does not return a core model".konsist {
  functions().mustNot(reason = "a core model is returned", howToFix = listOf("Map it to a *Response")) { function ->
    val models = function.containingFile.imports.map { it.name }.filter { it.startsWith("com.example.core.model.") }
    val type = function.returnType?.text.orEmpty()
    models.any { Regex("\\b${it.substringAfterLast('.')}\\b").containsMatchIn(type) }
  }
}
```

It sees what is written: a function without a return type, or `import com.example.core.model.*`, gets past the example. Add a condition for each that the project's code uses, or tell the user.

## What a JSON, YAML, XML or Markdown file holds

The blocks for JSON, YAML, XML and Markdown (`jsonFileContent { }`, `yamlFileContent { }`, `xmlFileContent { }`, `markdownFileContent { }`) are allow-list based (a key, element, attribute or heading that is not listed is a violation) and experimental, as `ktFileContent { }` is. Each comes from a module of its own that `scaffold` does not add: add `testImplementation("me.tbsten.katachi:katachi-json:<the katachi version>")` (or `-yaml`, `-xml`, `-markdown`) to the verification module, in the form the `katachi` line has, and import `me.tbsten.katachi.json.jsonFileContent` and the like. The layout entry is `"package".jsonFile()`, `"*".yamlFile()` (or `"*".ymlFile()`), `"AndroidManifest".xmlFile()` or `"*".markdownFile()`. A block reads only the files of its own extension (`.json`, `.yaml`, `.xml`, `.md` / `.markdown`): a `.yml` file is read by `ymlFileContent { }` / `ymlFileSchema(…)`, or by `yamlFileContent(includeYml = true) { }`, and a block whose Role has files and none of that extension is reported as not checked. For the words inside the braces, read the module's API reference: https://tbsten.github.io/katachi/api-docs/katachi-json/llms.txt (and `katachi-yaml`, `katachi-xml`, `katachi-markdown`). A schema given as a URL is fetched on every check; one that refers to another URL with `$ref`, or whose `pattern` only JavaScript accepts, stops the check with an error, so run the check once after writing it.

## What a build file or another file may contain

A hook of `gradle { }` belongs to no Role of yours. Where the definition is split into files, it goes in a group file of its own, `gradle/GradleGroup.kt`, (create the directory first), and in `ProjectArchitecture.kt` `gradleGroup()` replaces the `gradle()` call (the Gradle Roles stay as they were; the block only adds to them). Do not put helper functions or `val`s in `ProjectArchitecture.kt`: with `katachiDefinition()` that file may hold nothing but `val projectArchitecture`.

```kt
@file:OptIn(ExperimentalKatachiApi::class)

package com.example.test.architecture.gradle

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.gradle.gradle

// project(":feature:cart"), project(path = ":feature:cart") and projects.feature.cart
private val featureDependency = Regex("""\b(project\(\s*(path\s*=\s*)?":feature:|projects\.feature\.)""")

fun DeclarationContainerScope.gradleGroup() = gradle {
  buildScript {
    fileConstraint("a feature module does not depend on another feature module") { subject ->
      buildList {
        for (file in subject.files) {
          if (!file.startsWith("feature/")) continue
          subject.textOf(file).lines().forEachIndexed { index, text ->
            if (!featureDependency.containsMatchIn(text.substringBefore("//"))) return@forEachIndexed
            add(
              FileConstraintFailure(
                file = file,
                declaration = text.trim(),
                line = index + 1,
                reasons = listOf("Not allowed" to "a dependency on a :feature: module"),
                howToFix = listOf("Move what both features need into a core module"),
              ),
            )
          }
        }
      }
    }
  }
}
```

- `subject.files` are paths relative to the project root, with `/`. A `buildScript { }` constraint receives the build file of **every** module, so narrow it by path as above.
- Read a file with `subject.textOf(file)`. Going through its lines, as above, reports every offence; `subject.lineOf(file, regex)` is the number of the first line that matches, or `null`, for a rule one line can break. A failure prints its `line` only together with a `declaration`. A file is plain text here: comments and other spellings of the same thing are yours to handle.
- `reasons`, `allowed` and `howToFix` take plain values, as above (`allowed = "Allowed here" to listOf(entry)`), and need no import besides `FileConstraintFailure`.
- With several rules, take each out into a `private` function under `gradleGroup()`. Its receiver is `me.tbsten.katachi.dsl.GradleRoleScope`, not `RoleScope`: `private fun GradleRoleScope.featureDependencyConstraint() = fileConstraint("…") { subject -> … }`.
- For a file of a Role, the same `fileConstraint` goes in a function the Role calls: `private fun RoleScope.xNoHttp() = fileConstraint("…") { subject -> … }`.

## Do not skip a rule because another tool has it

If detekt, ktlint, Android Lint or a compiler plugin checks something similar, the rule still belongs in katachi when it is part of what a Role is. Leave it out only when the other tool already fails the build and cannot be suppressed per file.

## Then

Run the check (steps 4 to 7 of the loop in [README.md](README.md)). For a new rule, new violations are a normal result:

- **It found existing code that breaks the rule.** That also proves that the part of the rule it breaks fires; the other parts still need the probe below. Do not loosen the rule to get to 0, and do not rewrite the code without asking. Leave the rule in and the check red, and list the violations for the user with what each would take to fix. Say that **CI fails until they are fixed** if it runs the check (`./gradlew test` and `./gradlew check` do), and offer the baseline ([../fix-violations/README.md](../fix-violations/README.md), "Tolerating what is there now") if they want to merge the rule first.
- **It found nothing.** Then see it fire once: write one temporary file that breaks it, run the check, delete the file. A rule with several parts needs each part broken once: every forbidden package, and for an allow-list one import of each kind the team wants out. To break a rule about a build file, add a line and take the same line out again (`projects.feature.cart` compiles only where the settings file enables `TYPESAFE_PROJECT_ACCESSORS`; elsewhere probe `project(":feature:cart")` alone). One run can prove several rules.
