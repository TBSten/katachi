# Setting up katachi in a project of up to about 2000 source files

**This page is all you need; do not open the step pages of [README.md](README.md) as well.** A link below is for the one case it names. Work in the numbered order, one round for each number where you can: every extra round sends everything you have read once more.

**The setup is finished when the last command of section 7 (`left`) names nothing but questions for the user.** Do not stop before it to ask whether to go on: a definition without the rules of the project's documents, or a page without its record, is an unfinished setup.

**Going on with a setup that stopped half way** (`start` said that a `check-list.html` is there already): the items it names are the work of the sections below. `architecture-test/` exists: go on at section 4, after a short section 2. What the page's report says about Roles and rules is a draft of the earlier session: check it against the documents and the code, and let `roles` (6) rewrite the Roles from your definition.

## 1. Start

In the Gradle root directory, if you have not run it yet (`<skill>` is the directory of `SKILL.md`; `ja` instead of `en` when the user wrote to you in Japanese):

```sh
python3 <skill>/scripts/checklist.py start en
```

It makes the working directory (`<workdir>` in the commands below; the output names it) with `check-list.html` (a page for the user: a checklist and a report on the codebase), checks the environment, and prints the project's files. No Python 3, or no `katachi` command: [step0/0-2-working-directory.md](step0/0-2-working-directory.md), [without-the-katachi-command.md](without-the-katachi-command.md). `doctor` says that Kotlin is too old: [when-kotlin-is-too-old.md](when-kotlin-is-too-old.md).

## 2. Read the project, once

In one or two commands: the documents (`README`, `CONTRIBUTING`, `AGENTS.md`, `CLAUDE.md`, `docs/`, ADRs), the CI workflow, the build file of one module of each kind, and **one or two files of each kind** of source file, not all of them. For the rest `grep -rn '^import\|class \|interface \|object '` on a directory tells you what you need.

- The documents say what is meant to be, the code what is. Use the team's words as names. A rule the documents state goes into the definition; where the code breaks it or the documents are silent, that is a question for the user, not a rule of yours.
- Every file git does not ignore needs a Role, an untracked one too, and not only the Kotlin ones: SQL, YAML, scripts, resources, `.gitignore`.

## 3. Create the verification module

```sh
katachi scaffold --package <root package>     # the package all modules of this project share (`com.example.app` in the examples below)
```

It creates `architecture-test/` and adds it to the settings file (and to the version catalog). Do not edit what it wrote, with one exception: when the project lists its repositories in each build file and not in the settings file, give `architecture-test/build.gradle.kts` a `repositories { mavenCentral() }` block now, or the first run stops with `no repositories are defined`. Do what its output asks for, if it asks for something. An error about the test framework or the catalog: [step2/2-1-scaffold.md](step2/2-1-scaffold.md). The user wants no Konsist (the placement of files only): [without-konsist.md](without-konsist.md) first.

## 4. Write the whole definition

All files in one go, constraints included, below `architecture-test/src/test/kotlin/<package>/test/architecture/`:

```
ProjectArchitecture.kt            exists; add the header and the calls
<Role>Role.kt                     a Role outside any group (README.md, the CI workflow)
<group>/<Group>Group.kt           a group: only calls its Roles and nested groups
<group>/<Role>Role.kt             a Role of the group
<group>/<sub>/<Sub>Group.kt       a nested group
```

```kt
// ProjectArchitecture.kt. scaffold wrote `val projectArchitecture = architecture { }`: keep the name and the package,
// add the `@file:OptIn` line, these imports, `: Architecture` and the calls, and declare nothing else in this file
@file:OptIn(ExperimentalKatachiApi::class)

package com.example.app.test.architecture

import com.example.app.test.architecture.feature.featureGroup
import com.example.app.test.architecture.gradle.gradleGroup
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.*
import me.tbsten.katachi.konsist.katachi.katachiDefinition

val projectArchitecture: Architecture = architecture {
  title = "Example app"

  katachiDefinition(rootPackage = "com.example.app.test.architecture")  // keep: the Roles for the files of architecture-test
  gradleGroup()  // without a rule on build files: gradle(), import me.tbsten.katachi.dsl.gradle.gradle

  featureGroup()
  ciWorkflow()  // a Role outside any group: CiWorkflowRole.kt beside this file, written like ViewModelRole.kt
}
```

**Every other file of the definition starts with the `OptIn` line and its `package`**, a group's file and the file of a Role outside any group too. The imports of katachi you need not write: the command of section 5 starts by adding the ones a file uses, and those of functions in another package of the definition (`featureGroup` above): `Unresolved reference 'mainSourceSet'` or `Expression expected, but package name found` means that it did not run: start every check with it, after an edit by hand too.

```kt
// feature/FeatureGroup.kt
@file:OptIn(ExperimentalKatachiApi::class)

package com.example.app.test.architecture.feature

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.*
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.*
import me.tbsten.katachi.konsist.declarations.ktFileContent

fun DeclarationContainerScope.featureGroup() = "Feature".group {
  summary = "One module per screen"

  viewModel()
}
```

```kt
// feature/ViewModelRole.kt
@file:OptIn(ExperimentalKatachiApi::class)

package com.example.app.test.architecture.feature

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.*
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.*
import me.tbsten.katachi.konsist.declarations.ktFileContent

fun DeclarationContainerScope.viewModel() = "ViewModel".role {
  summary = "The state holder of one screen"
  example("feature/home/src/main/kotlin/com/example/app/feature/home/HomeViewModel.kt")

  layout {
    "feature" / capture("feature") / mainSourceSet / kotlin / "com/example/app/feature" / capture("feature") / "*ViewModel".ktFile()
  }

  viewModelFileContent()
}

private fun RoleScope.viewModelFileContent() = "a ViewModel does not use the data layer".ktFileContent {
  `package`(matchingDirectory)
  fileAnnotation("*")
  `import`("**")
  not.`import`("com.example.app.core.data.**")
  required(`class`, fileName) { allow(anythingElse) }
}
```

**One Role or one group in each file.** Roles and groups are UpperCamelCase, and each name is used once in the whole definition (`CoreTest` and `ServerTest`, not `Test` twice). The file and its function follow the name: `ViewModelRole.kt` has `viewModel()` (the Role's name with a lowercase first letter: `GitHubWorkflow` has `gitHubWorkflow()`) and its `private` helpers, `FeatureGroup.kt` has `featureGroup()`; the package equals the directory, whose name starts lowercase. No group called `Build` or `Out` (`.gitignore` hides `build/`), no Role called `Readme` (use `ProjectReadme`).

**One Role = one kind of file,** which one `summary` describes and one set of constraints fits: all `*UseCase.kt` are one Role, a class and its test are two. At most 5 Roles directly in a group; nest groups as module → layer → kind. `documented = false` (a line in the Role's braces, under its `summary`) on generated files, tool configuration and single files such as `README.md`, `AGENTS.md` or LICENSE (one Role for each of them).

**Paths** are written only inside a Role's `layout { }`, and start at the project root (in a project of one module, at the source set: `mainSourceSet / kotlin / "com/example/app" / …`).

- `"*ViewModel".ktFile()` adds `.kt` (so `"Main".ktFile()` and `"*".ktFile()`, never `"Main.kt".ktFile()` or the call inside the quotes, `"*.ktFile()"`: that one compiles and matches nothing), `"build.gradle".ktsFile()` adds `.kts`; any other file is written in full: `"*.sql".file()`, `"README.md".file()`. A plain string at the end is a directory without its files: `"scripts" / "*.sh".file()` declares the files.
- `*` is one level or part of a name, the empty part too (`"?*Command"` leaves out `Command.kt`); `**` is any number of levels. Use `**` only where the depth varies. Two Roles must not claim the same file. No catch-all (`"**" / "*".ktFile()`) without a constraint, under one directory neither, and none over several packages of a module even with one (`roles` refuses it: a Role for each package or kind of file): name the kinds (`"deploy" / "**" / "*.yaml".file()`, not `"deploy" / "**" / "*".file()`).
- `capture("feature")` twice in a path: both places must have the same value.
- Source sets: `mainSourceSet`, `testSourceSet`, `kotlin`, `"java"`, `"resources"`. `"commonMain".sourceSet` is `src/commonMain` (no `"src"` in front of it; `"*Main".sourceSet` takes each of them): `"shared" / "core" / "commonMain".sourceSet / kotlin / "com/example/core" / "*".ktFile()`.
- `gradle()` covers all Gradle files (build and settings files, `gradle.properties`, the version catalog) and the wrapper with `gradlew` and `gradlew.bat` (`gradle(requireWrapper = false)` without one), not `buildSrc`. No Role of yours declares one of them. `"docs".ignore()` leaves out a whole directory whose content nobody checks.
- Your test Roles name the modules they cover: `"**"` would also claim the files of `architecture-test`.

**Constraints.** Go through every rule of the documents, and through what all files of a Role share already. A constraint is a `private` function under the Role, never inside the Role's braces; one `ktFileContent { }` for each Role of Kotlin files. It rejects what no line allows, so keep the lines for `` `package` ``, `fileAnnotation("*")` and `` `import` ``. Be no stricter than the rule:

| The rule | Lines (in place of the last two of the example; `` `import`("**") `` above them stays) |
|---|---|
| must not import X | `` not.`import`("X.**") `` (one pattern in each; `.except("X.y.**", "X.z.**")`) and `allow(anythingElse)` |
| of our own code, only A | `` not.`import`("com.example.**").except("com.example.a.**") `` and `allow(anythingElse)` |
| may import only A and B, libraries too | `` `import`("A.**") `` and `` `import`("B.**") `` in place of `` `import`("**") ``; `allow(anythingElse)` |
| not another feature | `` not.`import`("com.example.feature.**").except("com.example.feature.${captureValue("feature")}.**") `` |
| one class named like the file | ``required(`class`, fileName) { allow(anythingElse) }``, and **no** `allow(anythingElse)` beside it: that would let any second class in. Without the `{ }` the class may have no member |
| with modifiers or another kind | exact, in front: ``required(internal, `class`, …)``, `data`, `expect`, `actual`, `` `interface` ``, `` `object` ``, each with its `{ allow(anythingElse) }`; `internal.optional()` accepts both |
| no rule on the declarations (functions only, mixed files) | `allow(anythingElse)` alone: without any such line every declaration is rejected |
| implements X | ``required(`class`, fileName).superclass("X") { … }``, with modifiers ``required(internal, `class`, fileName).superclass("X") { … }``; `fileName.removeSuffix("Impl")` is a plain `String` |
| has one function | inside the `{ }`: ``required(operator, `fun`, "invoke")(anyArgs()).count(1..1)`` with `allow(anythingElse)`. The brackets with the parameters are never left out, and a function gets no `{ }`; `suspend.optional()` as the first argument accepts both |

These words need no import. Something else about Kotlin declarations: `grep` it in https://tbsten.github.io/katachi/guides/kt-file-content/kotlin-mapping.md .

A rule on build files goes into `gradle/GradleGroup.kt`. Another kind of file: the same `fileConstraint` in a `private fun RoleScope.…` that the Role calls.

```kt
// gradle/GradleGroup.kt
@file:OptIn(ExperimentalKatachiApi::class)

package com.example.app.test.architecture.gradle

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.*
import me.tbsten.katachi.dsl.gradle.gradle

private val featureDependency = Regex("""\b(project\(\s*(path\s*=\s*)?":feature:|projects\.feature\.)""")

fun DeclarationContainerScope.gradleGroup() = gradle {
  buildScript {  // the build file of every module; also settingsScript { }, versionCatalog { }
    fileConstraint("a feature does not depend on another feature") { subject ->
      buildList {
        for (file in subject.files.filter { it.startsWith("feature/") }) {
          subject.textOf(file).lines().forEachIndexed { index, text ->
            if (!featureDependency.containsMatchIn(text.substringBefore("//"))) return@forEachIndexed
            add(
              FileConstraintFailure(  // of `dsl.*`, no import of its own. With the names: more parameters lie between these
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

## 5. Run it until only real violations are left

```sh
python3 <skill>/scripts/checklist.py <workdir>/check-list.html imports; mkdir -p build/katachi; ./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all > build/katachi/test.log 2>&1; grep -E '^e: |^ *\[[A-Z][A-Za-z]+\] |Katachi check|BUILD|Could not connect|What went wrong' build/katachi/test.log | grep -v MissingDescription | sort | uniq | head -60
katachi lint
```

- `imports` writes the header and the imports that a file of the definition lacks, and moves a call out of the quotes (`"*.ktFile()"`).
- `Could not connect to the Gradle daemon`, or `Operation not permitted` on a path in `.git`: a sandbox. Run Gradle, `katachi lint` and that command with the permission that lifts it, now and later.
- `[Unexpected…]`: a file no Role covers (`[UnexpectedDirectory]`: a directory no layout reaches, with all its files). Declare it in the Role that describes it or in a new one. For a file that has a Role: is the Role's function called from its group? `[UnsatisfiedFileConstraint]`: read its paragraph in the log (`grep -A14`). Most files of a Role fail: your rule is wrong. A few fail: a finding. **Leave the code as it is**, and record it (6).
- `lint` prints advice (where it names step 3-2 or 3-3, the rules are those of section 4). Always fix `Roles that seem to hold files of different kinds` (one Role for each kind), `Files not split` (one Role or group in each file) and `Flat groups` (nest them), and put `documented = false` under the `summary` of the Roles it lists. For the rest, `Roles that start or end with the same word` too, rename nothing the team named (`Repository` / `RepositoryImpl`, `ServerMain` in a group `Server`): a line of reason in your final message is enough. Run the check once more after a change.

## 6. Prove that it fails, and record

**A constraint that never fires looks the same as one that holds.** Write one file for each constraint that breaks it, and one stray file no Role covers (`Probe` in each name, and a name the Role's layout takes: `ProbeViewModel.kt`; for a build file, first `cp` it into `<workdir>` under a name of its own (`cp feature/home/build.gradle.kts <workdir>/home.build.gradle.kts`), then a line at its end that compiles, such as `val probe = project(":feature:home")` with a module that exists). They need not compile, except the line in the build file. Where a Role is one fixed file, break that file. Run the check of 5 once for all of them, see each constraint's name in the log, then delete the probe files by their names (no wildcard) and `cp` each build file back from `<workdir>` (not `git checkout`: it would also drop the user's own uncommitted edits).

Then fill in the page. The definition holds the details, so keep it short. First the Roles: this command writes all of them to the page from the definition and prints them (`katachi lint` has to have run since the definition last changed; the Roles you name get that importance, 1 to 5, the others 3):

```sh
python3 <skill>/scripts/checklist.py <workdir>/check-list.html roles ViewModel=5 UseCase=5 Repository=4
```

Then the rest, in one call. Its `report.roles` adds the rules: only the Roles that have one, with `name` and `group` exactly as the command above printed them (`Feature.Ui` for a nested group, `(root)` outside any group), and one `constraintOnly` entry for a rule on build files (the command above prints its `name` and `group`; give it an `importance`):

```sh
python3 <skill>/scripts/checklist.py <workdir>/check-list.html merge <<'JSON'
{ "checklist": {
    "meta": { "jvmToolchain": "17 (from scaffold's output)" },
    "changedFiles": [ { "path": "architecture-test/**", "change": "New", "summary": "The verification module and the definition (24 files)" } ],
    "violations": [ { "violation": "[UnsatisfiedFileConstraint] …", "location": "feature/…/X.kt", "whyNotFixed": "…", "suggestion": "…" } ] },
  "report": {
    "overview": { "language": "Kotlin 2.4.10", "frameworks": ["Ktor"], "appPackage": "com.example.app", "targets": ["JVM"] },
    "architecture": { "name": "…", "rationale": ["…"], "characteristics": ["…"] },
    "modules": [ { "path": "feature/home", "kind": "feature", "responsibility": "…", "buildFile": "feature/home/build.gradle.kts" } ],
    "roles": [ { "name": "ViewModel", "group": "Feature",
      "forbidden": [ { "text": "Using the data layer", "by": "ktFileContent", "how": "no import of com.example.app.core.data.**" } ] },
      { "name": "BuildScript", "group": "Gradle", "constraintOnly": true, "importance": 4, "note": "The build files of the feature modules",
      "forbidden": [ { "text": "A feature depending on another feature", "by": "fileConstraint", "how": "no project(\":feature:…\") line" } ] } ],
    "questions": [ { "id": "cq1", "question": "…", "observed": "…", "options": ["…", "…"], "recommendation": "A. …" } ] } }
JSON
```

A rule is an object in `allowed` or `forbidden` of its Role: `by` is `ktFileContent`, `fileConstraint` or `none`, with the pattern (for `none`, the reason) in `how`. `violations` and `questions` are `[]` when there is nothing, `frameworks` is `["none"]` without one. In Japanese on a Japanese page. Each command prints `written`; anything else means that nothing was written.

## 7. Finish

```sh
mkdir -p build/katachi; ./gradlew test :architecture-test:katachiDocs --console=plain > build/katachi/final.log 2>&1; grep -E 'Katachi check|BUILD|FAILED' build/katachi/final.log; git status --short
python3 <skill>/scripts/checklist.py <workdir>/check-list.html done all
python3 <skill>/scripts/checklist.py <workdir>/check-list.html left
```

In place of `test`, take the tasks the project's CI runs (`check`, `build`, or all of a list). Where the project's own linter (ktlint, detekt, spotless) flags a file of the definition, the `*` imports that `imports` wrote for one, do not rewrite them by hand: name it in the final message as a question (the module can be left out of that linter). Run `done all` when sections 2 to 6 are done and the first command ended with `BUILD SUCCESSFUL` or with violations you recorded: the items of the page are the work of those sections. Not there yet: do what is missing first. Fill in what `left` names, except the questions for the user.

The final message, in the user's language, from what is recorded:

- ✅ katachi is set up, or ⚠️ with the number of violations left. When `left` still names an item: ❌ not finished, what is missing and what comes next
- The page: `file://<absolute path of the working directory>/check-list.html`
- The rules now enforced, each in a few words, and that every one was seen to fail
- The questions with your recommendation, and what you decided while nobody could answer (the preferences of the page are the recommended ones)
- What changed (`architecture-test/`, the settings file, the catalog); that the definition needs a review; a line `start` put into git's local exclude file, or the `TO DO` it printed when it could not (it prints neither where git ignores the working directory already); a line `.gitignore` should get
- Whether CI runs the check already (`./gradlew test`, `check` and `build` do; a list of named tasks does not)
- What can come next, when they ask for it: a trial task, CI, documentation, code generation from templates (6-A to 6-D in [README.md](README.md))
