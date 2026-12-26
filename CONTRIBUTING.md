# Contributing to katachi

For people changing katachi itself. For how to use it, see the [README](README.md) and the [documentation site](https://tbsten.github.io/katachi/).

## What it is built with

| | Version |
|---|---|
| Gradle | 9.6.0 |
| Kotlin | 2.4.10 (2.3.0 for the IDE plugin only, kept in its own catalog) |
| JDK / toolchain | 17 (21 for the IDE plugin only) |
| kotest | 6.2.5 |

## What is in the repository

| Where | What it is |
|---|---|
| `katachi/`, `katachi-konsist/`, `katachi-gradle-plugin/` | The three published modules |
| `architecture-test/` | katachi's own architecture definition. Not published |
| `tool/dokka/` | The Dokka plugin behind the API reference. Not published |
| `benchmark/` | The JMH benchmarks. Not published. Not part of `check`; run them with `./gradlew :benchmark:jmh`. Which benchmarks watch which component is the table in `benchmark/README.md` |
| `katachi-intellij-plugin/` | The plugin for IntelliJ IDEA and Android Studio, a standalone Gradle build |
| `sample/` | The samples, each a standalone Gradle build |
| `docs/` | The documentation site |

## Samples

Four of them live under `sample/`. Each one's own README covers what it looks like and how to run it; what the samples share — design decisions and build setup — is in [`sample/README.md`](sample/README.md).

| Sample | What it is |
|---|---|
| [`sample/jvm`](sample/jvm/README.md) | A minimal Ktor server |
| [`sample/android`](sample/android/README.md) | A multi-module Android app, with real Compose and AndroidX dependencies |
| [`sample/kmp`](sample/kmp/README.md) | An Android + iOS KMP project, with real Compose Multiplatform dependencies |
| [`sample/custom-processor`](sample/custom-processor/README.md) | A hands-on tour of writing your own processor |

All four use the plugin and `gradle()`, and commit the documentation `katachiDocs` generates for them. Only jvm, android and kmp use `.template { }` and baseline.

## Checking

```shell
./gradlew check          # the library; needs neither an Android SDK nor Kotlin/Native
./gradlew checkSamples   # every sample, one after another, through its own wrapper
./gradlew checkSampleJvm # just one (the Android and KMP samples need an Android SDK)
./gradlew checkIdePlugin # buildPlugin test verifyPreview of the IDE plugin (needs a JDK 21)
```

- The samples are standalone builds, not subprojects of the root, so `./gradlew check` does not run them. The root project has no sources; it only aggregates the API reference and carries the tasks that run the samples.
- The IDE plugin is a standalone build too, run by neither `check` nor `checkSamples`. Its first run downloads the IntelliJ Platform SDK (a whole IDE). Its screen goldens (`verifyPreview`) were made on macOS and do not match byte for byte on other systems. The smoke test that starts a real IDE (`integrationTest`) is run by hand. Build a zip to try in your own IDE with `./gradlew buildPlugin -Pkatachi.timestampVersion`: its version then carries the build time, as in `0.2.0-261106_1850`, so Install Plugin from Disk… does not refuse it for a version that is already installed.
- `gradle/libs.versions.toml` is the single source of truth for the Kotlin, katachi, kotest and JUnit versions of the library and the samples (the IDE plugin is a standalone build and reads its own `katachi-intellij-plugin/gradle/libs.versions.toml`; only its version comes from the root's `katachi`, and `publish.yml` attaches its zip to the GitHub Release). The samples read it as `libs` and keep their own dependencies in their own catalog, `sampleLibs` (see [`sample/README.md`](sample/README.md)).
- CI is `.github/workflows/ci.yml`: on every push to `main` and every pull request, the library and each of the four samples in their own step, the documentation site build in a `docs` job, and the IDE plugin in a job of its own on macOS. The benchmark jobs (`bench-jmh`, `bench-real-project`, `bench-store`) run on the same triggers. Their comparison only goes to the job summary, and a slowdown does not fail the build. `bench-store` adds the results to the history on `gh-pages`, on `main` only.
- The check that the `katachi` command starts is `.github/workflows/cli-smoke.yml`. On pull requests that change `katachi-script` and the like, and on pushes to `main`, it starts `bin/katachi` and `bin/katachi.cmd` with a real `kotlin` on Linux and Windows and checks `--version`, `doctor`, `scaffold` and a `*.katachi.kts`. It does not look at the Homebrew formula or the Scoop manifest (a person checks them once after a release, with `brew install` and `scoop install`). `bin/katachi.cmd` is kept with CRLF line endings (`.gitattributes`)

## Trying the katachi command locally

The `katachi` command lives in `katachi-script`. To try a change, publish it to mavenLocal and load it from a `*.local.main.kts` at the repository root. `*.local.main.kts` is gitignored, so keep as many throwaway scripts as you like.

```shell
./gradlew :katachi:publishToMavenLocal :katachi-script:publishToMavenLocal -Pkatachi.skipSigning
```

```kotlin
// try.local.main.kts
@file:DependsOn("me.tbsten.katachi:katachi-script:0.3.0") // the katachi version in gradle/libs.versions.toml

import me.tbsten.katachi.script.*

val katachi = Katachi(defaultPackage = "com.example.app", lang = ja)

println(commands(katachi.doctor, katachi.scaffold.`test-framework`(kotest)))      // only prints the commands it built
val status = katachi.command("--version").execute()                              // runs one (in this same JVM)
// main(arrayOf("lint", "--help"))                                                // the same entry point as the command line
```

```shell
kotlin try.local.main.kts
```

- Without `-Pkatachi.skipSigning`, the signing task fails on a machine with no GPG key.
- `@file:DependsOn` looks in `~/.m2/repository` first, so no `@file:Repository` is needed.
- Publish again after each change. If compilation still sees the old API, delete the script cache of `kotlin` (`~/Library/Caches/main.kts.compiled.cache` on macOS).
- `execute()` on `scaffold` writes files into the current directory.
- `main(...)` exits the JVM when the command ends with a non-zero status.

## Writing code

- Kotlin code follows [`docs/internal/kotlin/kotlin.md`](docs/internal/kotlin/kotlin.md); exceptions and error messages follow [`docs/internal/kotlin/errors.md`](docs/internal/kotlin/errors.md).

## Writing documentation

- The documentation site is `docs/` (Astro + Starlight). First run `./gradlew generateApiDocs` at the repository root to prepare the API reference (`docs/public/api-docs/`; it's gitignored, and the link check fails without it), then `pnpm install` in `docs` and `pnpm run build` to build it, link check included.
- **Japanese is the source; English is a translation.** Write `docs/src/content/docs/ja/`, `README.ja.md` and `CONTRIBUTING.ja.md`, and translate the English side from them. Do not add anything to the English side alone (see [`docs/CLAUDE.md`](docs/CLAUDE.md)).

## Writing the impact

In pull requests, tickets and investigation reports, write the impact of a change in the shape below. It is a summary of the whole change, so a reader can see at a glance what happened where. Which files and which Roles changed, and by how many lines, is left to the katachiDiff comment attached to every pull request (do not repeat it in the body).

```md
### Impact

#### Main changes

- CLI
  - new: `katachi <file>.katachi.kts` … runs the script
- konsist
  - update!: ktFileContent … enum entries fall under deny by default
    - Before: ``allow(enum, `class`, "Color")``
    - After: ``allow(enum, `class`, "Color") { allow(entry, "*") }``

#### Minor changes

- core
  - fix: katachiDiff › ignore() locations … not counted as no role

#### Tests and verification

- script: 13 cases in `KatachiScriptSpec` (CI)
- IDE plugin: the platform tests run for the first time on CI (not checked locally)
```

Write it in three levels: **change group › component › kind: location … what changed**. Heading depth may follow wherever it is placed (the pull request template starts at `## Impact`, and puts "Tests and verification" in its own `##` beside it).

### Change groups

Keep all three headings. When a group has nothing, write "None" instead of removing it (so it is not mistaken for something forgotten).

| Group | What goes in it |
|---|---|
| Main changes | The purpose of the pull request or ticket itself; changes users notice. A change marked `!` always goes here, however small it looks |
| Minor changes | Fixes made along the way, wording, internal tidying — changes users will hardly notice |
| Tests and verification | Tests added, and how far the change was checked (locally, on CI, not checked) |

### Components

Pick names from this list. The source of truth for the names an impact section of a pull request can use is `component` in [`.github/scripts/pr.schema.json`](.github/scripts/pr.schema.json) (core down to the second level, such as `core/DSL`; the IDE plugin down to the second level, such as `IDE plugin/MCP`, and to the third only inside the editor, such as `IDE plugin/エディタ/ガター`), and this table explains what each covers and where it lives (a test fails when the table and the schema disagree). "Scope" is the word used as the scope in a ticket name `type(scope): summary`. For core, "Where" is the package under `katachi/src/main/kotlin/me/tbsten/katachi/`. For the IDE plugin, it is the package under `me/tbsten/katachi/intellij/` in `main` and `shared` of `katachi-intellij-plugin/src/`.

| Component | What it covers | Where | Scope |
|---|---|---|---|
| core | The katachi library itself | `katachi/` | `core` |
| └ DSL | The API for writing an architecture definition | `dsl/` | `core` |
| 　└ architecture | `architecture { }`, the entry point of a definition | `dsl/` | `core` |
| 　└ role / group | Role, group, metadata, naming, example | `dsl/` | `core` |
| 　└ layout | `layout { }`, selecting files, `gradle()`, modules | `dsl/`, `dsl/files/`, `dsl/gradle/` | `core` |
| 　└ fileConstraint | Constraints on file contents (what konsist and konture build on) | `dsl/` | `core` |
| 　└ template | `.template { }`, template sets | `dsl/` | `core` |
| └ checking | assert, validate, the shape of violations, Severity, layout warnings | `check/` | `core` |
| 　└ baseline | Reading and writing the baseline, stale entries | `check/`, `dsl/` | `core` |
| 　└ SARIF | The SARIF report | `report/` | `core` |
| └ processor API | `ArchitectureProcessor`, processor arguments, composition, running | `processor/` | `core` |
| └ IDE integration | The definition JSON the IDE plugin reads | `ide/` | `core` |
| └ built-in processors | The processors katachi ships with | | |
| 　└ katachiDocs | Documentation generation | `docs/` | `core` |
| 　└ katachiTemplate | Code generation from templates | `template/` | `core` |
| 　└ katachiDiff | Diff report and pull request comment | `diff/` | `diff` |
| 　└ katachiResolveRole | Asking which roles a path belongs to | `resolve/` | `core` |
| konsist | `ktFileContent`, `konsist { }` | `katachi-konsist/` | `konsist` |
| konture | `konture { }` | `katachi-konture/` | `konture` |
| json | `jsonFileContent { }`, `jsonFileSchema(...)` | `katachi-json/` | `json` |
| yaml | `yamlFileContent { }`, `yamlFileSchema(...)` | `katachi-yaml/` | `yaml` |
| xml | `xmlFileContent { }` | `katachi-xml/` | `xml` |
| markdown | `markdownFileContent { }` | `katachi-markdown/` | `markdown` |
| Gradle plugin | Tasks, `katachi { }` | `katachi-gradle-plugin/` | `gradle` |
| Actions | GitHub Actions users call with `uses:` (`diff-report`, `diff-report-comment`) | `diff-report/`, `diff-report-comment/` | `action` |
| CLI | The `katachi` command, brew | `katachi-script/cli/` | `cli` |
| script | The DSL for `*.main.kts` / `*.katachi.kts` | `katachi-script/src/` | `script` |
| IDE plugin | The plugin for IntelliJ IDEA and Android Studio | `katachi-intellij-plugin/` | `ide` |
| └ template generation (テンプレート生成) | The tool window, the generation dialog, New › katachi | directly under `presentation/`, `ui/`, `ide/dialog/`, `ide/newmenu/`, `ide/entry/`, `data/generate/`, `data/placement/` | `ide` |
| └ editor (エディタ) | What shows up or works in an editor that has a Kotlin file open | | |
| 　└ gutter (ガター) | The Role marks (the icons beside the line numbers) and their menu | `ide/gutter/`, `presentation/gutter/` | `ide` |
| 　└ violations (違反) | The underline and mark of a violation, Run Check, the baseline | `ide/sarif/`, `ide/rules/`, `ide/gutter/annotator/`, `data/sarif/`, `data/baseline/`, `presentation/rules/` | `ide` |
| 　└ notifications (通知) | The banners above the editor (the no role notification, "a template fits this file") | `ide/notification/` | `ide` |
| 　└ definition (定義) | What works in the files of the architecture definition (completion, definition errors, Role marks, Code Vision, Live Templates) | `ide/authoring/`, `ide/injection/`, `ide/definition/`, `data/definition/`, `presentation/authoring/` | `ide` |
| └ script | Completion for `*.katachi.kts` and running it with ▶ | `ide/script/`, `data/script/` | `ide` |
| └ MCP | The MCP tools for AI agents | `ide/mcp/` | `ide` |
| └ common (共通) | Loading the definition (finding the module, running Gradle, the definition JSON, reloading on change), settings, the plugin as a whole (version, supported IDEs) | directly under `ide/`, `model/`, `data/json/`, `data/detect/`, `data/gradle/`, `data/load/`, `data/watch/` | `ide` |
| skill | The Agent Skill users install with `gh skill install TBSten/katachi katachi` (installing, adding to and updating the definition, fixing violations) | `skills/katachi/` | `skill` |
| docs | The documentation site, README | `docs/`, `README*.md` | `docs` |
| CI / development (no user impact) | Workflows, pull request template, CONTRIBUTING, architecture-test, benchmark, `tool/` (not the actions given to users: those are Actions) | `.github/`, `architecture-test/`, `benchmark/`, `tool/` and so on | `ci` |
| sample | The samples | `sample/` | `sample` |

katachiDocs, katachiTemplate, katachiDiff and katachiResolveRole are processors inside core, so as components they belong to core. Name a part inside core by its innermost name in the list, at the head of the location and joined with "›" (for example, under core: `update: katachiDiff › Importance … measured against a fixed 400 lines`). There is no need to trace it from the outside, as in `DSL › layout ›`.

For the IDE plugin, pick one of the eight by feature, under their Japanese names: `IDE plugin/テンプレート生成`, `IDE plugin/エディタ/ガター`, `IDE plugin/エディタ/違反`, `IDE plugin/エディタ/通知`, `IDE plugin/エディタ/定義`, `IDE plugin/script`, `IDE plugin/MCP` and `IDE plugin/共通`. Do not write just "IDE plugin" or "エディタ". Pick among the four of the editor by which file and where it shows up (the mark of a violation is 違反, not ガター; what shows up in a definition file is 定義). `IDE plugin/script` is writing and running `*.katachi.kts` in the IDE; the DSL itself is script. What users never see, such as the debug menu, the preview and the tests, is CI / development (no user impact).

### Kinds of change

The source of truth for the kinds is also `kind` in [`pr.schema.json`](.github/scripts/pr.schema.json).

| Kind | Meaning | Example |
|---|---|---|
| `new` | Something that can now be done | CLI / `new: hoge command` |
| `update` | The look, behavior or default of an existing feature changes | core / `update: katachiDiff › Importance … measured against a fixed 400 lines` |
| `fix` | A bug was fixed; behavior just returns to what is correct | core / `fix: katachiDiff › ignore() locations … not counted as no role` |
| `delete` | A feature or API was removed | core / `delete: layout › .module { } … removes the deprecated API` |

When users must rewrite their code or definitions to compile or to keep the check green, add `!` after the kind (`update!`, `delete!` and so on) and always put a Before / After right below it. That Before / After is reused as-is for the migration steps in the release notes.

### Where to write it

| Place | How |
|---|---|
| Pull request body | All three levels after the tickets (and related pull requests) (fill in the [pull request template](.github/pull_request_template.md)). Opening it with [`.github/scripts/pr.py`](.github/scripts/pr.py) builds this frame, the badges and the impact labels from a JSON in the shape of the [schema](.github/scripts/pr.schema.json). Put the detailed account of what was done after it |
| Ticket | When filing, write the planned impact in the summary. After merging, copy it from the pull request into the results |
| Investigation report | For each option, line up "the impact if this option is taken" in the same shape to compare them |
| Chat reports | Shrink it to one line (for example `Impact: CLI new / IDE plugin/MCP new×2 / konsist update!`) |

Release notes can be built by collecting the pull requests' impacts and listing them per component: `!` → breaking changes, `new` → new features, `update` → changes, `fix` → fixes.

## Pull request labels

Every pull request gets `影響:〜` (impact) and `規模:〜` (size) labels, so the list of pull requests shows what each one touches and how big it is, and can be filtered by component. The names, colors and descriptions of the `影響:〜` labels are written once, in [`impact-components.json`](impact-components.json) at the repository root; `python3 .github/scripts/pr.py generate` makes [`.github/labels.json`](.github/labels.json), the component list of `pr.schema.json` and the badges from it, and a test fails when they are stale. The `規模:〜` and `レビュー:〜` labels are written by hand in `.github/labels.extra.json`. A change to `labels.json` on main is applied to GitHub by the [PR labels](.github/workflows/pr-labels.yml) workflow.

| Label | Who adds it | How |
|---|---|---|
| `影響:<component>` | Whoever opens the pull request (agents too) | One per component written under "Main changes" in the impact. Several are fine |
| `規模:小`・`規模:中`・`規模:大` | The workflow | Re-set to exactly one on every push, from the counted changed lines. No need to add it by hand |
| `レビュー:不要`・`レビュー:必要` | The workflow ([Review level label](.github/workflows/review-level-label.yml)) | Re-set to exactly one on every push, from the verdict of `katachiReviewLevel`. It only labels; it neither approves nor merges. No need to add it by hand |

### Impact labels

Pick the component names from the list in "Writing the impact". They are the same names as the "影響コンポーネント" column of the Notion tickets.

- For core, go down to the second level (`影響:core/DSL`, `影響:core/検査`, `影響:core/processor API`, `影響:core/IDE 連携`, `影響:core/katachiDocs`, `影響:core/katachiTemplate`, `影響:core/katachiDiff`, `影響:core/katachiResolveRole`)
- For the IDE plugin too, go down to the second level, and to the third only inside the editor (`影響:IDE plugin/テンプレート生成`, `影響:IDE plugin/エディタ/ガター`, `影響:IDE plugin/エディタ/違反`, `影響:IDE plugin/エディタ/通知`, `影響:IDE plugin/エディタ/定義`, `影響:IDE plugin/script`, `影響:IDE plugin/MCP`, `影響:IDE plugin/共通`). The label from before the split, `影響:IDE plugin`, stays on past pull requests and is not put on new ones
- Parts deeper inside core are rounded up to the second level (layout, role, group, fileConstraint, template → `影響:core/DSL`; baseline, SARIF → `影響:core/検査`)
- CLI and script share one label (`影響:CLI・script`)
- Components that only appear under "Minor changes" or "Tests and verification" get no label (users barely notice those changes)
- When the impact is rewritten, bring the labels in line

Example: if the main changes are `konsist` and `CLI`, the labels are `影響:konsist` and `影響:CLI・script`.

### Size labels

| Label | Counted changed lines (additions + deletions) |
|---|---|
| `規模:小` | Fewer than 100 |
| `規模:中` | 100 to 499 |
| `規模:大` | 500 or more |

Files that are not read line by line in a review are not counted: tests (`src/test/`, `src/jvmTest/`, `src/testFixtures/`, `test/`, `e2e/`, `*.test.ts`, `test_*.py` and so on), snapshots and goldens, images, videos and fonts, lock files and the Gradle wrapper, English translations (the English docs pages, `README.md`, `CONTRIBUTING.md`, `skills/katachi/assets/en/`), and the docs frozen per version (`docs/src/content/docs/0.3/` and so on). The list itself is in [`.github/scripts/pr-labels.py`](.github/scripts/pr-labels.py).

The workflow cannot label a pull request from a fork, so a maintainer adds the labels.
