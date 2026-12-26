### 6-D. (After reporting in 6) Set up code generation from templates

Do this only for the Roles, among the proposals recorded in step 6, that the user agreed to.

**When something here is not enough, read the page on generating code from a template**: https://tbsten.github.io/katachi/guides/generate-code-from-template.md . The words `.template { }` offers (the `*Parameter()` functions such as `stringParameter()`), why you don't write the destination path, and what happens when a file already exists are all there. When unsure about a signature, read the llms.txt in "When unsure about an API" in 3-1 instead of guessing (the entry point for `.template { }` is https://tbsten.github.io/katachi/api-docs/katachi/me.tbsten.katachi.dsl/template.html.md ).

1. Check the proposals (`templates` and `templateSets` in the report; without a working directory, what the user asked for). **Each Role in `templateSets[].members` needs its own `.template { }` first** (step 2); the set is written after them (step 2-B).
2. Attach `.template { }` to a file declaration in that Role's `layout { }`. **`.template` is an extension function, so add `import me.tbsten.katachi.dsl.template` to the file you write it in** (`capture()`, `captureValue()` and the like are members of their blocks and need no import). **`.template { }`, `capture()` and `captureValue()` are experimental APIs, so that file also starts with `@file:OptIn(ExperimentalKatachiApi::class)` and `import me.tbsten.katachi.ExperimentalKatachiApi`.** The examples below show only the Role, without those lines and the imports. **Base its content on the `basedOn` file** (or on two or three real files of the Role: what they share goes in the template, and what differs is a parameter, with a default only when one value is right for most). **Leave an empty line before the closing `"""`**, as in the examples: `trimIndent()` drops the last line break, and the generated file would end without one. The destination path comes from the `layout { }` declaration itself, so don't write it on the template's side

   ```kt
   "UseCase".role {
     layout {
       "domain/src/main/kotlin/com/example/app/domain/useCase" / "${capture("name")}UseCase".ktFile()
         .template {
           val name = captureValue("name")
           """
             package com.example.app.domain.useCase

             interface ${name}UseCase {
               suspend operator fun invoke()
             }

           """.trimIndent()
         }
     }
   }
   ```

   **For a Role whose destination directory has a wildcard (`*`), name that `*` with `capture()`.** A `capture()` used once accepts the same files as the `*` it replaces, so the check's result doesn't change. Using the same name in two places is different: it adds the condition that both places have the same value (see "Name every `*`" below). Attaching `.template { }` to a path that still has an unnamed `*` or `**` fails when layout is expanded (`assert()` when the check runs). Read the value inside the template with `captureValue("name")` (don't redeclare it with `stringParameter()` — the names collide and it fails)

   ```kt
   "ViewModel".role {
     layout {
       // was "feature" / "*" / mainSourceSet / kotlin / "com/example/app/feature" / "*" / "*ViewModel".ktFile()
       "feature" / capture("feature") / mainSourceSet / kotlin /
         "com/example/app/feature" / capture("feature") /
         "${capture("name")}ViewModel".ktFile()
           .template {
             val feature = captureValue("feature")   // "home" for --arg feature=home
             val name = captureValue("name")         // "Home" for --arg name=Home

             """
               package com.example.app.feature.$feature

               class ${name}ViewModel

             """.trimIndent()
           }
     }
   }
   ```

   For a directory's `*`, rewrite the `"*"` in `"feature" / "*" / ...` as `capture("feature")`. With more than one `*`, write a `capture()` for each, as in `"feature" / capture("feature") / capture("layer") / ...`.

   **Name every `*` left in the directory part of the destination.** If the module directory's `*` and the package directory's `*` get the same value, as in the ViewModel example above (`"feature" / capture("feature") / … / "com/example/app/feature" / capture("feature")`), write one name (`capture("feature")`) in both. katachi checks that the two places have the same value, and reports a file where they differ as `[CaptureMismatch]`. That is a new condition on the files that are there now, so tell the user about it. If the values may differ, give each its own name. If even one unnamed `*` is left, an error occurs when layout is expanded for the file with `.template { }` attached (`assert()` catches it; it doesn't wait for `katachiTemplate` to run).

   **If the package directory's name differs from the module directory's name (module `appConfig` and directory `appconfig`, for example), give that directory's `*` its own name, separate from the module's, and use its `captureValue()` in the package.** If you put the module's name (`captureValue("feature")`) in the package, you write a package that disagrees with its directory, and since both the check and the compiler pass, you won't notice.

   All there is to use is `stringParameter()` / `booleanParameter()` / `intParameter()` (optionally with `default = ...`), `enumParameter()` (given `entries` or a default value), plus `capture("name")` — embeddable anywhere in a layout's directory or file name — to name a wildcard in the destination, and, to read its value, `captureValue("name")` (inside the template). Do not add other words by guessing.
   **2-B. Gather templates that are created together into a template set.** Do this for each entry of `templateSets` the user agreed to, once every member Role has its `.template { }`. A set is declared where a Role is (a helper function you add to a `*Group.kt` is `private`), in the same `architecture { }` or group (`"Name".templateSet { }` is a member of `DeclarationContainerScope`, like `"Name".role { }`), and it is experimental too, so its file starts with the `@file:OptIn(ExperimentalKatachiApi::class)` line and imports `me.tbsten.katachi.ExperimentalKatachiApi` (add both to a file that lacks them). In a split definition it goes in the group's own file (`feature/FeatureGroup.kt`), next to the calls of its Roles. Everything in the example is a member of the block and needs no import. (For more than the example shows: https://tbsten.github.io/katachi/api-docs/katachi/me.tbsten.katachi.dsl/-template-set-scope/index.html.md and https://tbsten.github.io/katachi/api-docs/katachi/me.tbsten.katachi.dsl/-template-set-member-scope/index.html.md ; the guide above does not cover sets yet.)

   ```kt
   "NewFeature".templateSet {
     title = "New feature"
     summary = "A screen and its ViewModel"
     val feature by stringParameter()   // asked for once, as --arg feature=...
     val name by stringParameter()
     template("Feature.Screen") {       // the Role's full name
       arg("feature", feature)          // each member gets only what arg(...) passes
       arg("name", name)
     }
     template("Feature.ViewModel") {
       arg("feature", feature)
       arg("name", name)
     }
   }
   ```

   - **A member is named as `--arg template=` names a Role** (`Group.Role`, or the Role alone while it is unambiguous), never relative to the set. Members are generated in the order written.
   - **Only `arg(...)` reaches a member.** A set's parameter with the same name as a member's is not passed on by itself. Give each member every parameter it has no default for, including the names given to wildcards with `capture("…")` in its path.
   - **Read a parameter's value only inside a member's block** (`arg("name", name)`, or `name.replaceFirstChar(Char::uppercaseChar)`). Reading it in the set's own block (`if (withTest) template(…)`) fails with `ValueReadOutsideMember`: which templates a set has cannot depend on a value.
   - Check what it generates before you trust it: `./gradlew :architecture-test:katachiTemplates` lists every template and set, and with `--arg template=<set>` the members of one and their destination paths. If a set does not resolve, the error lists the specifiers you can write.
3. A template's own parameters (`--arg name=...`) can be passed as-is, with no setting needed on the module side. What is accepted is exactly the set of names the named Role's `.template { }` declares, plus the names given to wildcards in its `layout { }`; a typo still fails, as before, with `Unknown processor argument(s): ...`
4. Generate one file (**for a template set, generate the set: its members are the files**), and confirm right after that **the test adds no violation**: 0 violations, or only the ones recorded in the checklist's `violations` (the summary's diff from the previous run adds none). The check does not compile what was generated: also run the `compileKotlin` of the module it landed in (`./gradlew :feature:home:compileKotlin`), and `diff` the file with a real one of the Role. `--arg template=` takes the Role's full name: `Group.Role` if there is a group (`Outer.Inner.Role` with nested groups), or just the Role name if there is none. The Role name alone also works while no other Role has the same name.

   ```sh
   ./gradlew :architecture-test:katachiTemplate --arg template=UseCase --arg name=Sample
   ./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all
   ```

   For a Role whose wildcard was named, pass that value too. **A directory's value becomes the destination path as it is, even if no such directory exists** (a typo creates the file in a directory that isn't there). Pass the name of a directory that exists.

   ```sh
   ./gradlew :architecture-test:katachiTemplate --arg template=ViewModel --arg feature=home --arg name=Sample
   ./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all
   ```

   For a set, pass the set's name and its own parameters only: `--arg template=Feature.NewFeature --arg feature=home --arg name=Sample` writes every member.

   If the generated file shows up as a violation, check that the path of the file declaration `.template { }` is attached to is right.
5. **Delete the generated file(s), since they were only for checking** (unless the user says to keep it). After deleting it, run the check once more ([run-the-check](../../run-the-check/README.md)) and confirm the same: 0 violations, or only the ones in `violations`.

   If 6-C committed the generated pages, the definition changes above change them too: run `./gradlew :architecture-test:katachiDocs` again and commit the pages with the definition, or `--arg mode=check` fails in CI.

Record the files you created or changed: `python3 <skill>/scripts/checklist.py <workdir>/check-list.html merge` with `{"checklist": {"changedFiles": [{"path": "…", "change": "New", "summary": "…"}]}}` on stdin (`Modified` for a changed file; the entries are added). Then mark `6-4` done: the same command with `done 6-4`.

**Steps 6-A to 6-D are optional.** The checklist treats them as optional too, and they do not count toward progress or step 5.

> **The session may end here.** The next session finds the working directory (the directory with `check-list.html` below the project root), reads the checklist's JSON, and goes on from there: from the first item that is not done, or, once step 5 is done, from what the user asks for (6-0, or one of 6-A to 6-D). The sections are in the table in `references/setup/README.md`. The previous session's results are in the checklist and the report; if `tmp/katachi-command.txt` is there, run katachi the way it says, and put a `JAVA_HOME=<path>` it starts with in front of `./gradlew` too (0-1). Do not rely on the conversation's memory.
