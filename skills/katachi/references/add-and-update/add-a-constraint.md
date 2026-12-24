# Add a rule the team wants enforced

Placement says where a file is. Many conventions are about what is inside it: "a ViewModel does not import `android.*`", "a repository implementation is `internal`", "every feature module's namespace matches its package". These are constraints on contents.

Read the documentation before writing one: https://tbsten.github.io/katachi/guides/kt-file-content/ . For signatures, the API reference: https://tbsten.github.io/katachi/api-docs/katachi-konsist/llms.txt .

## Where the rule goes

| The rule is about | Write it as |
|---|---|
| What a Kotlin file of one Role may declare or import | `ktFileContent { }` in a function the Role calls (from `katachi-konsist`) |
| A build file (`build.gradle.kts`, settings, the version catalog) | `fileConstraint("…") { subject -> … }` in a `gradle { }` hook: `buildScript { }`, `settingsScript { }`, `versionCatalog { }` |
| What a JSON, YAML, XML or Markdown file of one Role holds (keys and the types of their values, elements and attributes, front matter, headings and links) | `jsonFileContent { }`, `yamlFileContent { }`, `xmlFileContent { }` or `markdownFileContent { }` in a function the Role calls (from `katachi-json`, `katachi-yaml`, `katachi-xml`, `katachi-markdown`) |
| A JSON or YAML file that already has a JSON Schema | `jsonFileSchema("…")` or `yamlFileSchema("…")` in a function the Role calls: a URL, a path from the project root, or a `JsonElement` |
| Any other file's contents, or what the blocks above cannot say | `fileConstraint("…") { subject -> … }` in a function the Role calls (`private fun RoleScope.xNoHttp() = fileConstraint(…) { … }`, called from `"X".role { xNoHttp() }`) |

`ktFileContent { }`, `fileConstraint` and `FileConstraintFailure` are experimental: a file that uses one starts with `@file:OptIn(ExperimentalKatachiApi::class)` and `import me.tbsten.katachi.ExperimentalKatachiApi`. Two of them also need an import of their own: `import me.tbsten.katachi.konsist.declarations.ktFileContent` for `ktFileContent { }`, and `import me.tbsten.katachi.dsl.FileConstraintFailure` for the failures a `fileConstraint` returns (`fileConstraint` itself needs none). Pass the reasons, allowed entries and fixes to it as plain values: `FileConstraintFailure(file, reasons = listOf("Missing" to text), howToFix = listOf("sentence"))`. Read a covered file with `subject.textOf(file)`. When the check looks at one file at a time and most files are fine, write it as `buildList { for (file in subject.files) { … continue … add(FileConstraintFailure(…)) } }`: `continue` skips a file that is fine, so the lambda never returns `null` for it.

`ktFileContent { }` is allow-list based: the imports and declarations you list are what is allowed, and anything else is a violation. "Must not import X" is written by listing what may be imported and leaving X out.

The blocks for JSON, YAML, XML and Markdown are allow-list based in the same way (a key, element, attribute or heading that is not listed is a violation) and experimental in the same way. Each comes from a module of its own that `scaffold` does not add: add `testImplementation("me.tbsten.katachi:katachi-json:<the katachi version>")` (or `-yaml`, `-xml`, `-markdown`) to the verification module, in the form the `katachi` line has, and import `me.tbsten.katachi.json.jsonFileContent` and the like. The layout entry is `"package".jsonFile()`, `"*".yamlFile()` (or `"*".ymlFile()`), `"AndroidManifest".xmlFile()` or `"*".markdownFile()`. A block reads only the files of its own extension (`.json`, `.yaml`, `.xml`, `.md` / `.markdown`): a `.yml` file is read by `ymlFileContent { }` / `ymlFileSchema(…)`, or by `yamlFileContent(includeYml = true) { }`, and a block whose Role has files and none of that extension is reported as not checked. For the words inside the braces, read the module's API reference: https://tbsten.github.io/katachi/api-docs/katachi-json/llms.txt (and `katachi-yaml`, `katachi-xml`, `katachi-markdown`). A schema given as a URL is fetched on every check; one that refers to another URL with `$ref`, or whose `pattern` only JavaScript accepts, stops the check with an error, so run the check once after writing it.

Write a constraint as a function the Role calls, not inside the Role's braces (`ktFileContent`, `<format>FileContent`, `<format>FileSchema`, `fileConstraint`, `konsist` and `konture` alike, however short). Put it under the Role in the same file, `private`, and not `inline` (a violation's declaration site is read off the stack trace). It is named `<role>FileContent()` for a `ktFileContent { }` or a `<format>FileContent { }`, `<role>FileSchema()` for a schema, and `<role><Rule>Constraint()` for the others. A constraint in a `gradle { }` hook is not inside a Role, so it stays there.

**Do not put a check that reads other Roles' files in a Role.** A `"...".konsist { }`, a `konture { }` or a `fileConstraint` is run against the files of the Role it is written in. One that goes looking for files of another Role ("every `*Screen` has a matching `*ViewModel`", "no file under `data/` is referenced from `ui/`") belongs to neither Role, and a reader of one Role cannot tell it reaches outside. Write it as an ordinary Konsist / Konture test in the verification module (a `@Test` next to the `architecture-test` one), where its scope is plain to see. A constraint that is only about the files of its own Role stays in the Role, as above.

```kt
fun DeclarationContainerScope.viewModel() = "ViewModel".role {
  layout { /* … */ }

  viewModelFileContent()
}

private fun RoleScope.viewModelFileContent() = ktFileContent {
  `package`("com.example.viewModel")

  // android.** is not listed, so importing it is a violation
  `import`("kotlin.**")
  `import`("kotlinx.coroutines.**")
  `import`("androidx.lifecycle.**")
  `import`("com.example.**")

  required(`class`, fileName) {
    allow(anythingElse)
  }
}
```

A `buildScript { }` constraint receives the build files of every module in `subject.files`; to look at one module, filter them by path inside the constraint (`subject.files.filter { it == "app/build.gradle.kts" }`).

Name the constraint after the rule (`"no android imports in ViewModel".ktFileContent { … }`), so a violation says which rule it broke.

## Do not skip a rule because another tool has it

If detekt, ktlint, Android Lint or a compiler plugin checks something similar, the rule still belongs in katachi when it is part of what a Role is ("a ViewModel does not call a repository directly" defines the ViewModel Role). Leave it out only when the other tool already fails the build and cannot be suppressed per file.

## Then

Run the check. A new rule often finds existing code that breaks it. Do not loosen the rule to get to 0 violations, and do not rewrite the code without asking: list the violations for the user, with what each would take to fix. If they want to fix them later, the baseline can hold the current ones ([../fix-violations/README.md](../fix-violations/README.md), "Tolerating what is there now").

Then make sure the rule really fires: with a green result, write one temporary file that breaks it, see the violation, and delete the file.
