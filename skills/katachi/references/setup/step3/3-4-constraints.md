### 3-4. Decide and write the constraints on contents

3-2 wrote where files go, and 3-3 tidied that up without changing the result. **This is the section where the result is allowed to change**: a constraint on contents finds code that breaks the project's conventions, and that is what it is for. A definition that only says where files go only ever tells you that a file is in the right place.

Start from the log 3-3 saved as `build/katachi/test-after-refactor.log` (the reference). Everything that is new in the check result after this section comes from a constraint you wrote here.

#### 1. Go through the rules of every Role and decide how each is checked

The candidates are already in the report: the `allowed` / `forbidden` of each entry of `roles` (1-1, 1-2), and the entries marked `constraintOnly`. Add the rules the code showed you that the documents did not say ("exactly one class per file, named like the file"). **Go through every entry of `allowed` and `forbidden` of every Role, one by one,** and give each one of these answers.

| `by` | Use it when the rule is about | Written as |
|---|---|---|
| `ktFileContent` | what a Kotlin file of the Role declares or imports (`package`, `import`, which classes and functions, their modifiers) | `ktFileContent { }` on the Role (`katachi-konsist`) |
| `jsonFileContent` / `yamlFileContent` / `xmlFileContent` / `markdownFileContent` | what a JSON, YAML, XML or Markdown file of the Role holds (keys and the types of their values, elements and attributes, front matter, headings and links) | `<format>FileContent { }` on the Role (`katachi-json`, `katachi-yaml`, `katachi-xml`, `katachi-markdown`) |
| `jsonFileSchema` / `yamlFileSchema` | a JSON or YAML file that already has a JSON Schema (a published one, or one kept in the repository) | `jsonFileSchema("…")` / `yamlFileSchema("…")` on the Role (`katachi-json`, `katachi-yaml`) |
| `fileConstraint` | the contents of any other file (properties, TOML, plain text), or something about a file that the blocks above cannot say | `fileConstraint("…") { subject -> … }` in the Role |
| `fileConstraint` | a build file (`build.gradle.kts`, settings, the version catalog) | `fileConstraint("…") { subject -> … }` in a hook of `gradle()`: `buildScript { }`, `settingsScript { }`, `versionCatalog { }` |
| `none` | a rule no constraint can state (judgement: "keeps a screen small"), or one an existing tool already fails the build on, with no per-file suppression (below) | not written; say why in `how` |

**Write the answer into the report, in the entry itself.** The entry changes from a string to an object, so what it says and how it is checked stay in one place:

```json
"forbidden": [
  { "text": "Using the Android framework", "by": "ktFileContent",
    "how": "imports only kotlin.**, kotlinx.coroutines.**, androidx.lifecycle.**, com.example.**; android.** is left out" },
  { "text": "Keeping a screen's state in a Composable", "by": "none",
    "how": "a matter of judgement; no constraint can say it" }
],
"allowed": [
  { "text": "Calling UseCases", "by": "ktFileContent", "how": "com.example.** (the UseCase package) is among the imports it may have" }
]
```

- `text` is the rule in the words the entry already had. Do not add a second entry for a rule that is there; turn that one into the object.
- `how` is one short line: the pattern the constraint holds the files to (what it lets in, or what it rejects). For `none`, it is the reason. The code itself does not go here; it is in the definition.
- A rule that has no entry yet (it came from reading the code now) is added to `allowed` or `forbidden` as an object.
- For a `constraintOnly` entry the rule goes in `forbidden` / `allowed` the same way, with `by: "fileConstraint"` and the hook in `how`.

**Do not drop a rule because something else covers it.** The project may already run detekt, Android Lint, ktlint or a compiler plugin of its own. In a real adoption the agent leaned so hard on avoiding duplication that it under-constrained, and **the only convention violation actually caught came from the existing checker.** Decide like this.

- **A convention that belongs to a Role goes into katachi.** "A ViewModel never calls a repository directly" *is* the definition of that Role. Another tool checking something similar does not change that — having it here keeps "what this Role is" in one place
- **The only safe thing to drop (`none`) is a rule an existing tool already fails the build on, with no per-file suppression.** If it can be suppressed file by file, katachi's copy still earns its place
- When unsure, write it. A constraint is easy to delete later

**No catch-all Roles.** A layout like `commonMain/**/*.kt` — "anything, as long as it is here" — looks like a check and is not one. In a real adoption this let **a test for the same responsibility be created somewhere else entirely, and accepted.** Every Role that has no pattern in its file name (`"*ViewModel".ktFile()`) needs at least one constraint on its contents here. If you cannot write one, say so in the warning on step 3 (0-3, "Progress").

#### 2. Write them

**Write each constraint as a function the Role calls, not inside the Role's braces.** `ktFileContent { }`, `<format>FileContent { }` and `<format>FileSchema(…)` (`jsonFileContent { }`, `yamlFileSchema(…)` and so on), `fileConstraint(…)`, `konsist { }` and `konture { }` all follow this, however short the constraint is. A Role that carries its constraints inline is hard to read: the `layout { }` that says where its files go is buried under what they may hold, and a long `ktFileContent { }` is where a Role definition grows to hundreds of lines.

- The function is `private fun RoleScope.<role>FileContent() = ktFileContent { … }` for a `ktFileContent { }` or a `<format>FileContent { }`, `private fun RoleScope.<role>FileSchema() = jsonFileSchema(…)` for a schema, and `private fun RoleScope.<role><Rule>Constraint() = fileConstraint("…") { … }` for the others (`viewModelFileContent`, `workflowFileSchema`, `stringResourceNoHttp`). Put it in the Role's own file, under the Role. The Role then reads as its `layout { }` followed by one call per constraint
- Do not make it `inline` (3-3: katachi reads a violation's declaration site off the stack trace)
- This is about a Role's braces. A constraint in a hook of `gradle()` (`buildScript { }`, `settingsScript { }`, `versionCatalog { }`) stays where it is: there is no Role of yours to read around it
- **A check that reads the files of other Roles is not a Role's constraint.** A `"...".konsist { }`, `konture { }` or `fileConstraint` that goes looking for files outside its own Role (a pairing between two Roles, a dependency from one Role's files to another's) is not written in a Role, nor in a function the Role calls. Write it as an ordinary Konsist / Konture test in the verification module, next to the `architecture-test`. If you find one while deciding the rules, put it there and say so in the report (`by: none`, with `how` naming that test)

The file that uses a constraint starts with the lines of the "experimental APIs" paragraph of 3-2 and has the imports of its list (`ktFileContent`, `FileConstraintFailure`). Read the `kt-file-content` page (3-1) before you write a `ktFileContent { }`.

A constraint on a file's imports goes in the `import` entries of `ktFileContent { }`. Only the `import`s you write are allowed, so "do not import this" is expressed by not listing that import. Many of a project's conventions are of this form.

```kt
fun DeclarationContainerScope.viewModel() = "ViewModel".role {
  layout { /* ... */ }

  viewModelFileContent()
}

private fun RoleScope.viewModelFileContent() = ktFileContent {
  `package`("com.example.viewModel")

  // android.** is not listed. Importing it is a violation
  `import`("kotlin.**")
  `import`("kotlinx.coroutines.**")
  `import`("androidx.lifecycle.**")
  `import`("com.example.**")

  required(`class`, fileName) {
    allow(anythingElse)
  }
}
```

A JSON, YAML, XML or Markdown file has a block of its own, one module per format. Like `ktFileContent { }` they are allow-list based: a key, an element, an attribute or a heading you did not write is a violation, and a violation points at the line of the file.

| File | Block | Module and import |
|---|---|---|
| JSON | `jsonFileContent { }`, `jsonFileSchema(…)` | `katachi-json`, `me.tbsten.katachi.json.*` |
| YAML | `yamlFileContent { }`, `yamlFileSchema(…)` for `.yaml`; `ymlFileContent { }`, `ymlFileSchema(…)` for `.yml` | `katachi-yaml`, `me.tbsten.katachi.yaml.*` |
| XML | `xmlFileContent { }` | `katachi-xml`, `me.tbsten.katachi.xml.*` |
| Markdown | `markdownFileContent { }` (or its short name `mdFileContent { }`) | `katachi-markdown`, `me.tbsten.katachi.markdown.*` |

- `scaffold` does not add these modules. Add the one you use to the verification module, next to the `katachi` line and in the same form (catalog alias or literal) and version: `testImplementation("me.tbsten.katachi:katachi-json:<the katachi version>")`. This and the version (upgrade) are the only edits to the scaffold-generated build file
- They are experimental APIs, as `ktFileContent { }` is (the "experimental APIs" paragraph of 3-2)
- The layout entry says the extension: `"package".jsonFile()`, `"*".yamlFile()` / `"*".ymlFile()`, `"AndroidManifest".xmlFile()`, `"*".markdownFile()` (or `"*".mdFile()`) (`me.tbsten.katachi.dsl.json.jsonFile` and so on, in `katachi` itself)
- **A block reads only the files of its own extension**, as `ktFileContent { }` reads only `.kt`: `.json`, `.yaml`, `.yml`, `.xml`, and `.md` / `.markdown`. For a Role that holds both `.yaml` and `.yml`, write `yamlFileContent(includeYml = true) { }` (or `yamlFileSchema(…, includeYml = true)`). A block whose Role has files and none of that extension (a `.babelrc`, an `.svg`) is reported as not checked: write a plain `fileConstraint { }` for such a file
- Read the API reference of the module before you write one (3-1): the words inside the braces differ by format
- A key, a name and a string value are patterns in the glob of a layout key and of a `ktFileContent { }` name (`*`, `?`, `[abc]`, `{a,b}`, and `\` before one of them to take it literally). A violation prints the line of the block that decided it as `Declared at:`, as `ktFileContent { }` does, so fix that line and not the block's first one

```kt
fun DeclarationContainerScope.packageManifest() = "PackageManifest".role {
  layout { "package".jsonFile() }

  packageManifestFileContent()
}

// The keys a package.json of this project has. A key that is not listed is a violation.
private fun RoleScope.packageManifestFileContent() = jsonFileContent {
  required("name") { string() }
  required("version") { string("*.*.*") }
  allow("scripts") { obj { allow("*") { string() } } }
}
```

`yamlFileContent { }` takes the same words as `jsonFileContent { }`. `xmlFileContent { }` is written with elements and attributes (`required("manifest") { requiredElement("application") { … }; allowAttribute("xmlns:android") }`), and `markdownFileContent { }` with front matter, headings and links (`frontMatter(required = true) { … }`, `requiredHeading(2, "Install")`, `allowLink("https:*")`).

**When the file already has a JSON Schema, check it against that instead of writing the keys again.** `jsonFileSchema(…)` and `yamlFileSchema(…)` take a URL, a path from the project root, or a `JsonElement`.

```kt
private fun RoleScope.workflowFileSchema() = yamlFileSchema("https://json.schemastore.org/github-workflow.json")
```

- A URL is fetched on every check, so the check needs the network. Prefer a schema file in the repository when the check also runs offline
- A schema that refers to another URL with `$ref`, or whose `pattern` only JavaScript accepts, stops the check with an error (for example the published schemas of `package.json`, ESLint and Renovate). Run the check once right after you write it; if it stops, write the keys with `<format>FileContent { }` instead

For what none of these can say (a file of another format, a rule about the text itself), `fileConstraint` receives the files of the Role in `subject.files` (project relative) and answers with the ones it rejects. Read a file from `subject.projectRoot`. It answers with an empty list when nothing is wrong, and throws when it could not check.

```kt
import java.io.File

fun DeclarationContainerScope.stringResource() = "StringResource".role {
  layout { /* "app/src/main/res/values/strings.xml" … */ }

  stringResourceNoHttp()
}

private fun RoleScope.stringResourceNoHttp() = fileConstraint("no hard-coded http:// URL in strings") { subject ->
  subject.files
    .filter { File("${subject.projectRoot}/$it").readText().contains("http://") }
    .map { FileConstraintFailure(it) }
}
```

A constraint on a build file goes in a hook of the `gradle()` block, as in `gradle { buildScript { fileConstraint("...") { subject -> ... } } }`. A `buildScript { }` constraint receives the `build.gradle(.kts)` of every module, the root included, in `subject.files`. To look at one module only, narrow `subject.files` by path inside the constraint (for example `subject.files.filter { it == "app/build.gradle.kts" }`). Writing a Role inside `gradle { }` with the same name as one of katachi's (`"BuildScript".role { }` and so on) raises a duplicate exception.

Constraint names follow `constraintNames` from 1-3. With `numbered`, prefix the name with the id of the question the constraint came from (`q3`, `cq2` and so on), as in `"q3: Does not import the android package".ktFileContent { }`. With `plain`, write the name without the id (`"Does not import the android package".ktFileContent { }`). Name the constraint after the rule, so a violation says which rule it broke.

A `fileConstraint` is only run when the test passes `FileConstraintCheck()` to `assert()` (2-1 says what happens with `--no-konsist`). The format blocks (`<format>FileContent { }`, `<format>FileSchema(…)`) are built on `fileConstraint`, so the same holds for them.

#### 3. Make sure each constraint really fires

A constraint that never fires looks the same as one that holds. **For every constraint you wrote, make one temporary change that breaks it** (a file with the forbidden import, a line the `fileConstraint` rejects), in one go for all of them. Run the check, and see that each constraint reports it. Then delete every temporary file and confirm with `git status` that nothing of it is left. Do this before you look at what the constraints found in the real code.

A constraint that did not fire is wrong (a layout that does not reach the file, a wildcard that is too wide): fix it and run again. Do not go on to the next part with one that is silent.

#### 4. Run it on the real code

Run the check the same way as in 3-3, keeping the log as `test-after-constraints.log`, and compare it with `test-after-refactor.log` as "Compare two runs" in [run-the-check](../../run-the-check/README.md) says.

```sh
./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all > build/katachi/test-after-constraints.log 2>&1; echo "gradle exit status: $?"
```

**What differs should be only new violations (`>` lines), and each of them should be a violation of a constraint you just wrote.** Anything else that changed (a `<` line, a `[UnexpectedFile]`) is a mistake in this section: fix it.

A new constraint often finds code that really breaks the rule. **Do not loosen the rule to get to 0 violations, and do not rewrite the code without the user's consent.** What to do with the violations is 4-2's job (the checklist's `violations` and `questions`, and the baseline when the user wants to tolerate what is there now), so do not open a second route here. What 3-4 has to do is tell 4-2 which is at fault:

- **A constraint that rejects most of its Role's files** is more likely a rule that is wrong or written too wide than a codebase that is wrong. Re-read the rule against the files and the documents (1-1) before you take it to 4-2. If the rule is what was wrong, fix it here and run again
- **A constraint that rejects a few files** is a finding. Leave it as it is, and write in the `questions` of 4-2 (with the files and the options "fix the code", "tolerate with a baseline", "the rule is wrong") what you found
- A constraint that rejects nothing is fine, once part 3 has shown it fires

In the report, the entry's `how` matches what ended up in the definition. Once the rules are decided, written and firing, and the check result is what you expect, before you mark `3-4` done, read the definition once more and confirm that no `ktFileContent` / `<format>FileContent` / `<format>FileSchema` / `fileConstraint` / `konsist` / `konture` is written inside a Role's braces (all of them are calls to the functions of part 2). Then mark `3-4` done.
