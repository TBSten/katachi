### 3-4. Decide and write the constraints on contents

3-2 wrote where files go, and 3-3 tidied that up without changing the result. **This is the section where the result is allowed to change**: a constraint on contents finds code that breaks the project's conventions, and that is what it is for. A definition that only says where files go only ever tells you that a file is in the right place.

**In a project done in one pass** (the table in [README.md](README.md)), do parts 1 and 2 before you write the Roles and part 3 after 3-3; of part 4 only what follows "A new constraint often finds" applies, read against `test-before.log`.

Otherwise start from the log 3-3 saved as `build/katachi/test-after.log` (the reference). Everything that is new in the check result after this section comes from a constraint you wrote here.

#### 1. Go through the rules of every Role and decide how each is checked

The candidates are already in the report: the `allowed` / `forbidden` of each entry of `roles` (1-1, 1-2), and the entries marked `constraintOnly`. Add a rule the documents do not say only when it is what makes the Role the kind it is and every file of the Role already follows it ("one class, named like the file"), and tell the user which ones came from the code. **Go through every entry of `allowed` and `forbidden` of every Role, one by one,** and give each one of these answers.

| `by` | Use it when the rule is about | Written as |
|---|---|---|
| `ktFileContent` | what a Kotlin file of the Role declares or imports (`package`, `import`, which classes and functions, their modifiers) | `ktFileContent { }` on the Role (`katachi-konsist`) |
| `fileConstraint` | the contents of any other file (XML, YAML, Markdown, properties), or something about a Kotlin file that `ktFileContent { }` cannot say | `fileConstraint("…") { subject -> … }` in the Role |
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
- A rule checked in two places (imports and the build files, say) names the main one in `by` and both in `how`.
- `how` is one short line: the pattern the constraint holds the files to (what it lets in, or what it rejects). For `none`, it is the reason. The code itself does not go here; it is in the definition.
- A rule that has no entry yet (it came from reading the code now) is added to `allowed` or `forbidden` as an object.
- For a `constraintOnly` entry the rule goes in `forbidden` / `allowed` the same way, with `by: "fileConstraint"` and the hook in `how`.

**Do not drop a rule because something else covers it.** The project may already run detekt, Android Lint, ktlint or a compiler plugin of its own. In a real adoption the agent leaned so hard on avoiding duplication that it under-constrained, and **the only convention violation actually caught came from the existing checker.** Decide like this.

- **A convention that belongs to a Role goes into katachi.** "A ViewModel never calls a repository directly" *is* the definition of that Role. Another tool checking something similar does not change that — having it here keeps "what this Role is" in one place
- **The only safe thing to drop (`none`) is a rule an existing tool already fails the build on, with no per-file suppression.** If it can be suppressed file by file, katachi's copy still earns its place
- When unsure, write it. A constraint is easy to delete later

**Every Role for Kotlin files whose layout is a wildcard without a name pattern** (`"model" / "*".ktFile()`; not `"*ViewModel".ktFile()`, and not a single file such as `README.md`) needs at least one constraint on its contents here (3-2, "Do not stop at placement"): a rule from the documents, or what all its files share already (one public class named like the file, only functions). If there is neither, invent none and say why in the warning on step 3 (0-3, "Progress").

#### 2. Write them

**How to write each kind, with an example to copy, is in [add-a-constraint.md](../../add-and-update/add-a-constraint.md)**: read it now (its last section, "Then", is replaced by parts 3 and 4 below). For rules about declarations, read the `kt-file-content` page (3-1) too. What matters most here (the words inside `ktFileContent { }`, such as `data`, `internal`, `fileName`, `matchingDirectory`, `anyArgs()` and `captureValue()`, need no import):

- A constraint is a `private` function under the Role, which the Role calls; never inside the Role's braces, and not `inline`. A constraint in a hook of `gradle()` goes in `gradle/GradleGroup.kt`.
- **Write the rule the team has, no stricter.** "Must not import X" is `` `import`("**") `` with `` not.`import`("X.**") ``. A list of allowed imports is for a rule that says what may be used; tell the user in step 6 that a new library then needs a line.
- Every `ktFileContent { }` needs a line for the package, the imports and `fileAnnotation("*")`, or it rejects the files that have one.
- A rule about one feature not using another: `` not.`import`("com.example.feature.**").except("com.example.feature.${captureValue("feature")}.**") ``, when the Role's layout has `capture("feature")`.
- "One class named like the file" is ``required(`class`, fileName) { allow(anythingElse) }``, for a data class ``required(data, `class`, fileName) { allow(anythingElse) }``, and `` `interface` `` or `` `object` `` in the place of `` `class` ``. **Without the `{ }` the class may have no member, its constructor properties included**, and every real file fails.
- A function always takes its parameters in a second pair of brackets: ``required(public, operator, `fun`, "invoke")(anyArgs())``, or `()` for none. `.returns("…")` and `.count(1..1)` come after them.
- Other lines that come up often in a `ktFileContent { }`: `` `package`(matchingDirectory) `` (the package equals the directory; use it when all the files do, `` `package`("**") `` otherwise), `.superclass("X")` (also for an implemented interface), `fileName.removeSuffix("Impl")` (`fileName` is a plain `String`), modifiers in front (`internal, `, `public, `, `data, `, `suspend.optional(), operator, `), `.count(1..1)` at the end.
- A check that reads the files of other Roles is an ordinary Konsist / Konture test in the verification module (a second `*Test.kt` beside `ProjectArchitectureTest.kt`; Konsist is on its classpath already). Say so in the report (`by: none`, with `how` naming that test).
- A Role inside `gradle { }` with the same name as one of katachi's (`"BuildScript".role { }`) raises a duplicate exception.

Constraint names follow `constraintNames` from 1-3. With `numbered`, prefix the name with the id of the question the constraint came from (`q3`, `cq2` and so on), as in `"q3: Does not import the android package".ktFileContent { }`. With `plain`, write the name without the id (`"Does not import the android package".ktFileContent { }`). Name the constraint after the rule, so a violation says which rule it broke.

A `fileConstraint` is only run when the test passes `FileConstraintCheck()` to `assert()` (2-1 says what happens with `--no-konsist`).

#### 3. Make sure each constraint really fires

A constraint that never fires looks the same as one that holds. **For every constraint you wrote, make one temporary change that breaks it** (a file with the forbidden import, a line the `fileConstraint` rejects), in one go for all of them. A rule with several parts needs one for each: every forbidden import, and for a `required` line a file that has no such declaration (`Missing`) besides one with a wrong name or modifier (`Not allowed`). Run the check, and see that each constraint reports it: the violations are indented in the log, so search with `grep -E '^ *\['`. Then delete every temporary file. A probe file need not compile: the verification module does not depend on it. With dozens of constraints, break them with a script that first copies the files it edits into `<workdir>/tmp/`, and copy them back. A rule about a file that has to exist (a build file, a single file) can only be broken by editing it: that is fine for the length of the run, and you take the edit back by hand, not with `git checkout`, which would also drop changes that were there before. Compare `git status --short` and `git diff --stat` with what they were before the probes. Do this before you look at what the constraints found in the real code.

A constraint that did not fire is wrong (a layout that does not reach the file, a wildcard that is too wide): fix it and run again. Do not go on to the next part with one that is silent.

#### 4. Run it on the real code

In a project done in one pass, go on to "A new constraint often finds" below.

Run the check the same way as in 3-3, keeping the log as `test-after-constraints.log`, and compare it with `test-after.log` as "Compare two runs" in [run-the-check](../../run-the-check/README.md) says.

```sh
./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all > build/katachi/test-after-constraints.log 2>&1; echo "gradle exit status: $?"
```

**What differs should be only new violations (`>` lines), and each of them should be a violation of a constraint you just wrote.** Anything else that changed (a `<` line, a `[UnexpectedFile]`) is a mistake in this section: fix it.

A new constraint often finds code that really breaks the rule. **Do not loosen the rule to get to 0 violations, and do not rewrite the code without the user's consent.** What to do with the violations is 4-2's job (the checklist's `violations` and `questions`, and the baseline when the user wants to tolerate what is there now), so do not open a second route here. What 3-4 has to do is tell 4-2 which is at fault:

- **A constraint that rejects most of its Role's files** is more likely a rule that is wrong or written too wide than a codebase that is wrong. Re-read the rule against the files and the documents (1-1) before you take it to 4-2. If the rule is what was wrong, fix it here and run again
- **A constraint that rejects a few files** is a finding. Leave it as it is, and write in the `questions` of 4-2 (with the files and the options "fix the code", "tolerate with a baseline", "the rule is wrong") what you found
- A constraint that rejects nothing is fine, once part 3 has shown it fires

In the report, the entry's `how` matches what ended up in the definition. Once the rules are decided, written and firing, and the check result is what you expect, before you mark `3-4` done, read the definition once more and confirm that no `ktFileContent` / `fileConstraint` / `konsist` / `konture` is written inside a Role's braces (all of them are calls to the functions of part 2). Then mark `3-4` done.
