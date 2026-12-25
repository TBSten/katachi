### 3-2. Write the definition

**The goal is a definition that runs.** When unsure about an API, read the llms.txt in "When unsure about an API" in 3-1.

**If `oneRolePerFile` from 1-3 is `yes` (the default), write it split from the start**: one file per Role and per group, in the shape below. Writing it in one file first and splitting it in 3-3 is the same work twice. With `no`, everything goes into `ProjectArchitecture.kt`.

The three kinds of file, with the imports they need (the documentation's snippets do not show them):

```kt
// ProjectArchitecture.kt: scaffold wrote it. Add the type `: Architecture`, the @file:OptIn and the calls
@file:OptIn(ExperimentalKatachiApi::class)

package com.example.app.test.architecture

import com.example.app.test.architecture.feature.featureGroup
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.konsist.katachi.katachiDefinition

val projectArchitecture: Architecture = architecture {
  title = "Example app"
  description = "…"

  katachiDefinition(rootPackage = "com.example.app.test.architecture")
  gradle()

  featureGroup()
}
```

```kt
// feature/FeatureGroup.kt: only calls the Roles (and groups) under it
package com.example.app.test.architecture.feature

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary

fun DeclarationContainerScope.featureGroup() = "Feature".group {
  summary = "One module per screen"

  viewModel()
}
```

```kt
// feature/ViewModelRole.kt: one Role; a function called from another package needs an import
@file:OptIn(ExperimentalKatachiApi::class)

package com.example.app.test.architecture.feature

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary

fun DeclarationContainerScope.viewModel() = "ViewModel".role {
  summary = "The state holder of one screen"
  example("feature/home/src/main/kotlin/com/example/app/feature/home/HomeViewModel.kt")

  layout {
    "feature" / capture("feature") / mainSourceSet / kotlin / "com/example/app/feature" / capture("feature") / "*ViewModel".ktFile()  // no ".kt": ktFile() adds it
  }
}
```

- `python3 <skill>/scripts/checklist.py <workdir>/check-list.html imports` adds the `@file:OptIn` line and the imports a file of the definition lacks: run it before each check.
- `title`, `summary`, `description` and `documented` are extension properties of a group block and a role block: each one you write there needs its import (or `me.tbsten.katachi.dsl.*`), or it fails with `Unresolved reference`. Directly in `architecture { }` they need none.
- In a path, `*` is one directory level or a part of a name, the empty part included (`"feature" / "*" / …`, `"mipmap-*"`, `"*Main"`; `"?*Command"` leaves out `Command.kt`), and `**` any number of levels. Write the package out as far as it is fixed (`"com/example/app/feature" / "*" / "ui"`), and use `**` only where the depth really varies: `kotlin / "**" / "ui"` accepts an `ui` directory anywhere.
- **`.ktFile()` and `.ktsFile()` add the extension themselves**: `"*ViewModel".ktFile()`, `"*".ktFile()`, `"build.gradle".ktsFile()`. `"*ViewModel.kt".ktFile()` looks for `*ViewModel.kt.kt`. Every other file is written in full: `"*.sql".file()`. One of these calls always ends a path to a file, for a fixed name too (`"Main".ktFile()`): a plain string is a directory.
- A path starts at the project root, so in a project of several modules with the module's directory: `"core" / "model" / mainSourceSet / kotlin / …`. Only in a project of a single module it starts at the source set: `mainSourceSet / kotlin / "com/example/app" / …`, `mainSourceSet / "java" / …`, `mainSourceSet / "resources" / …`.
- `me.tbsten.katachi.dsl.gradle.*` brings `mainSourceSet`, `testSourceSet`, `kotlin` and `gradle()`; `ktFile` and `ktsFile` are in `me.tbsten.katachi.dsl.kotlin`. `role { }`, `group { }`, `layout { }`, `capture()`, `fileConstraint`, `ignore()`, `file()`, `anyFile()`, `example()` and `/` are members of the scope: no import, but `capture()` and `fileConstraint` do need the `@file:OptIn` below.
- A constraint on build files is planned (a `constraintOnly` entry of the report)? Then write `gradleGroup()` in place of `gradle()` right away, as [add-a-constraint.md](../../add-and-update/add-a-constraint.md) shows it.
- **The same `capture("feature")` twice in one path** requires the two places to have the same value (`feature/cart` holds the package `….feature.cart`), and reports `[CaptureMismatch]` otherwise. Use it wherever a module's directory and its package repeat a name.
- For a constraint (3-4): `import me.tbsten.katachi.konsist.declarations.ktFileContent` and `import me.tbsten.katachi.dsl.RoleScope`.
- For a JSON, YAML, XML or Markdown file: `import me.tbsten.katachi.dsl.json.jsonFile` for `"name".jsonFile()` in a layout (likewise `dsl.yaml.yamlFile`, `dsl.xml.xmlFile`, `dsl.markdown.markdownFile`), and `import me.tbsten.katachi.json.jsonFileContent` for a `jsonFileContent { }` (from `katachi-json`; 3-4 has the other formats).
- `capture()`, `fileConstraint`, `FileConstraintFailure`, `ktFileContent { }`, the blocks of the format modules (`jsonFileContent { }`, `yamlFileSchema(…)` and so on) and `katachiDefinition()` are experimental: a file that uses one starts with the `@file:OptIn(…)` line and the import of `ExperimentalKatachiApi` above. Always `@file:`; an `@OptIn` on `val projectArchitecture` itself is a violation of `katachiDefinition()`.

#### Where the definition files go

**Unless the user says otherwise, follow this naming.** The files then line up the way the architecture does, so finding where a Role is written takes no searching.

```
<package>/test/architecture/
├── ProjectArchitecture.kt            the architecture { } itself; only calls the group functions
├── <Role>Role.kt                     a Role outside any group   e.g. ProjectReadmeRole.kt
├── <group>/<Group>Group.kt           a group's definition       e.g. app/AppGroup.kt
├── <group>/<Role>Role.kt             a Role the group calls     e.g. app/EntrypointRole.kt
└── <group>/<sub>/<Sub>Group.kt       a nested group's definition  e.g. domain/model/ModelGroup.kt
```

- Directory names are the group name with a lowercase first letter (group `Domain` → `domain/`; the group name itself stays UpperCamelCase). Roles get no directory of their own. File names are `<Group>Group.kt` for a group (`AppGroup.kt`) and `<Role>Role.kt` for a Role (`EntrypointRole.kt`). A function is named after its file: a group's keeps `Group`, a nested one's too (`AppGroup.kt` → `fun DeclarationContainerScope.appGroup()`, `ui/UiGroup.kt` → `uiGroup()`, not `ui()`), a Role's drops `Role` (`EntrypointRole.kt` → `entrypoint()`). The package declaration follows the directory
- If `nestedGroups` from 1-3 is `no`, keep groups to one level and tell them apart by name instead of nesting
- Each file holds **exactly one** group or Role (a nested group gets a file of its own), and a group's file only calls the functions of the Roles under it
- Make the split functions extension functions on `DeclarationContainerScope`, and import them where they are called (an extension function cannot be called by its fully qualified name)

**Do not rename `val projectArchitecture` or move it to another package.** `katachi { architecture = "..." }` in the verification module's `build.gradle.kts` points at that fully qualified name. Splitting the definition into functions or files is fine (3-3).

You can write `title = "..."` and `description = "..."` at the top of `architecture { }`. They become the heading and body of the root page of the documentation generated in step 4 (they cannot be set from `build.gradle.kts`). Take their content from `overview` / `architecture` in the step 1 report.

#### One Role = one kind of file

**A Role (`"Name".role { }`) stands for one kind of file. What bundles different kinds of files is a group (`"Name".group { }`).** Pack different kinds of files into one Role and neither its `summary` nor its `ktFileContent { }` fits all of them any more, and the generated documentation shows a box that anything goes into.

**Name Roles and groups alike in UpperCamelCase** (`"ViewModel".role { }`, `"Feature".group { }`, `"BuildLogic".group { }`): both show up as they are in the generated documentation and in `katachiTemplate`'s `template=Group.Role`. Only the directories of a split definition start lowercase.

Decide whether files belong in the same Role with these three questions. If any file gets a "no", split the Role.

- Does the Role's one-sentence `summary` describe every file?
- Does every file follow the same naming and placement rule (rather than exceptions listed one by one)?
- Does every `ktFileContent { }` constraint you would write for the Role apply to every file?

The other way round, **it is not one Role per file either.** Eighteen `*UseCase.kt` files are one Role, `UseCase`. The snippet a violation's `How to fix:` offers names the Role after the file (`"GetUserUseCase"` and so on), so do not paste it as is — rename it to the kind.

Files directly under the root also get one Role per kind (README, LICENSE, `.gitignore`, …), never one Role for all of them. Write the file directly under its Role's `layout { }` (`"README.md".file()`): no directory is needed. With 6 or more of them, nest them in groups of up to 5 (documents, CI, tools): `katachi lint` lists a group with 6 or more Roles directly in it.

**For the Gradle files (the wrapper, settings, each module's build script, `gradle.properties`, the version catalog; Groovy or Kotlin), do not write Roles yourself: write the one line `gradle()`.** katachi declares a `Gradle` group split into one Role per kind of file (it comes with the star import of `me.tbsten.katachi.dsl.gradle.*`). Only `buildSrc` and builds added with `includeBuild`, which it does not cover, need Roles of your own. The four wrapper files (`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`) are required, and a missing one is `[MissingFile]`. When the project has no wrapper, or keeps only part of it, write `gradle(requireWrapper = false)` instead.

A constraint on the contents of a build file (the ones marked `constraintOnly` in the report) is not a Role either; it is written in a hook of the `gradle()` block, in 3-4. In 3-2 write only the `gradle()` line. A Role outside `gradle { }` that declares a build file claims the same file as katachi's `BuildScript` and becomes `[AmbiguousLayout]`.

Shapes that turned up again and again in real projects, and what to write instead:

| Packed into one Role | Instead |
|---|---|
| `ProjectMeta` / `RootDoc` holding `README`, `LICENSE`, `CONTRIBUTING`, `CLAUDE.md` | `"Meta".group { }` with one Role per kind: `"ProjectReadme".role { layout { "README.md".file() } }`, `"License".role { … }` (not `Readme`: 1-2) |
| `AgentAndCiConfig` holding `.claude/`, `.github/`, `.run/` | One Role per tool (`ignore()` in each is fine if you do not check the contents) |
| `AndroidApp` holding a whole module (Manifest, Activity, `res/`) | The module as a group, with a Role per kind inside |
| Production code and its tests | A Role of their own for the tests |

#### Do not stop at placement

In 3-2 you write **where the files go**. The constraints on their contents (`ktFileContent { }`, `jsonFileContent { }` and the other format blocks, `fileConstraint`) are decided and written in 3-4, once the placement is right.

**Do not write catch-all Roles.** A layout like `commonMain/**/*.kt` — "anything, as long as it is here" — looks like a check and is not one. In a real adoption this let **a test for the same responsibility be created somewhere else entirely, and accepted.** Give a Role a pattern in the file name wherever one exists (`"*ViewModel".ktFile()`). A Role that has none (everything in one directory, say) is not left as it is: it needs a constraint on its contents, which 3-4 writes. Note the Role in the `note` of its `roles` entry in the report ("needs a constraint, 3-4") so 3-4 does not miss it.

#### The verification module needs Roles too

The verification module is checked like any other module. Its `build.gradle.kts` is covered by `gradle()`, but the definition files and the test under `<verification module>/src/test/kotlin/` need a Role, or they come back as `[UnexpectedFile]` (3-3 assumes they have one).

**When the project uses the konsist backend (`katachi-konsist` is a dependency of the verification module, the default), the `katachiDefinition(rootPackage = "…")` line above does it.** It declares four Roles in a group named `KatachiDefinition`, and checks the files against them:

| File | What it may hold |
|---|---|
| `ProjectArchitecture.kt` | Nothing but `val projectArchitecture: Architecture`, with the type written out and no annotation on it. No helper function, no other `val` |
| `**/*Group.kt` | One public function named after the file (`FeatureGroup.kt` → `featureGroup()`). A `val` that several Roles share goes here, without a modifier (`internal` and `const` are rejected), and `private` helpers |
| `**/*Role.kt` | One public function named after the file (`ViewModelRole.kt` → `viewModel()`), and `private` helpers |
| `*Test.kt` directly in the root package | The test |

- **The package of every file equals its directory** (`feature/ViewModelRole.kt` is in `….architecture.feature`), and a Kotlin file of any other name there is an `[UnexpectedFile]`. A file that does not fit (a layout function shared by several Roles, say) gets a Role of its own through `additional { … }` of the call.
- **Your own test Role must not match these files too.** `"**" / testSourceSet / kotlin / "**" / "*Test".ktFile()` also claims `ProjectArchitectureTest.kt` and gives `[AmbiguousLayout]`: name the modules whose tests it covers.
- `moduleDir = "…"` when `meta.moduleDir` is not `architecture-test`. A name, a file name or a constraint is changed from the call (`group = { fileName = "*Domain" }`, `role = { content { `import`("**") } }`), not by copying the group out. When the project already has a group for these files and wants only some of the Roles, borrow them one by one inside it: `katachiDefinition.role(rootPackage = "...") { ... }` (also `.entry`, `.group`, `.architectureTest`).

Without the konsist backend, write the group by hand: [without-konsist.md](../without-konsist.md).

If scaffold created `<verification module>/.gitignore` (it does when the project's `.gitignore` does not already ignore `build/`), that file needs a Role too, or step 4 reports it as `[UnexpectedFile]`. Declare it next to the root `.gitignore`, for example `"**/.gitignore".file()` in the `GitIgnore` Role.

Fill in the `architecture { }` in `<verification module>/src/test/kotlin/<package>/test/architecture/ProjectArchitecture.kt`.

#### Run it and save the result

Once written, run it once and **save the output as the reference log** (not to be confused with katachi's `baseline()` in 4-2). 3-3 and 3-4 compare against it.

```sh
mkdir -p build/katachi
./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all > build/katachi/test-before.log 2>&1; echo "gradle exit status: $?"
```

([run-the-check](../../run-the-check/README.md) says how to read the log.)

What you need here is **for it to compile and for the check to run to the end.** Failing with `Katachi check failed: ...` is fine (violations are dealt with in step 4). If a compile error or a Gradle error keeps the check from running, fix it and run it again.

Record the files you created or changed in `changedFiles` (the split files can be one entry by directory or wildcard; files already recorded in 2-2 need not be recorded again), mark `3-2` done, and run:

```sh
katachi lint
```

It reads the definition as Gradle evaluates it (it runs `./gradlew :architecture-test:katachiInternalDefinitionJson`, so the first run takes a while) and lists the Roles that look like they hold different kinds of files. What it lists is dealt with in the 3-3 checklist. If the definition does not compile, `lint` checks nothing: it prints the compile errors and exits 1, so fix them and run it again.
