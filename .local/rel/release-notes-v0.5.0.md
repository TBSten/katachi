[![katachi](https://img.shields.io/badge/katachi-0.5.0-blue)](https://central.sonatype.com/artifact/me.tbsten.katachi/katachi/0.5.0) [![Gradle plugin](https://img.shields.io/badge/Gradle%20plugin-0.5.0-blue)](https://plugins.gradle.org/plugin/me.tbsten.katachi/0.5.0) [![IDE plugin (experimental)](https://img.shields.io/badge/IDE%20plugin%20(experimental)-0.5.0-orange)](https://github.com/TBSten/katachi/releases/download/v0.5.0/katachi-intellij-plugin-0.5.0.zip) [![Docs](https://img.shields.io/badge/docs-v0.5-blue)](https://tbsten.github.io/katachi/)

![JDK 17+](https://img.shields.io/badge/JDK-17%2B-informational) ![Kotlin 2.2+](https://img.shields.io/badge/Kotlin-2.2%2B-informational) ![Gradle 8.0+](https://img.shields.io/badge/Gradle-8.0%2B-informational)

## New features

`katachiDefinition()` · `ktFileContent` `.count()` · `katachi lint` · Windows / Linux CLI (Scoop) · `-Dkatachi.projectRoot` · `katachiDocs` HTML / JSON · IDE plugin gutter icons

<details>
<summary>Details of the new features (9)</summary>

- **`katachiDefinition()`**: declare where the definition files live (the roles of a definition, such as Group / Role / Spec files) with one call, and get a check for each of them. Invalid arguments are all reported at once. See: [ktFileContent](https://tbsten.github.io/katachi/guides/kt-file-content/)
- **`.count(2..10)` in `ktFileContent`**: a line can now say how many declarations may appear. See: [ktFileContent](https://tbsten.github.io/katachi/guides/kt-file-content/)
- **`katachi lint`**: points out constraints (`ktFileContent`, `fileConstraint`, `konsist`, `konture`) written directly inside a Role, and nudges you to split a role's definition into functions or to use `katachiDefinition()` instead of borrowing its four roles one by one. It now reads the evaluated definition instead of scanning text. See: [katachi CLI](https://tbsten.github.io/katachi/guides/cli-and-script/cli/)
- **Windows and Linux support for the CLI and `katachi-script`**: `katachi.cmd`, a zip distribution, a Scoop manifest, and Linux Homebrew. `katachi -v` is an alias of `--version`. See: [katachi CLI](https://tbsten.github.io/katachi/guides/cli-and-script/cli/), [katachi-script](https://tbsten.github.io/katachi/guides/cli-and-script/katachi-script/)
- **`-Dkatachi.projectRoot`**: choose the tree to check instead of searching for the project root. The Gradle plugin passes it to tests and `katachi<Key>` tasks. See: [katachi CLI](https://tbsten.github.io/katachi/guides/cli-and-script/cli/)
- **`katachiDocs` output formats**: besides Markdown, `--arg format=html` and `--arg format=json`. Captures are now shown by name. See: [Document generation](https://tbsten.github.io/katachi/guides/document-generation/)
- **Better failure reports**: `CaptureMismatch` is grouped per wrong directory; SARIF `properties` carry `target` (file or declaration); `FileConstraintFailure(file, reasons = listOf("label" to text), ...)` can be built from plain values, and `textOf(file)` / `lineOf(file, regex)` read the subject.
- **`*.katachi.kts` scripts**: `exitProcess` is in the default imports; a script can be run from the gutter ▶ in the IDE. See: [katachi-script](https://tbsten.github.io/katachi/guides/cli-and-script/katachi-script/)
- **IDE plugin (experimental)**: gutter ◆ for class members, the `package` line and violating imports; Live Templates filled from the loaded definition..

</details>

<details>
<summary>Breaking changes and migration (3)</summary>

**`title` / `summary` / `description` / `documented` on `GroupScope` and `RoleScope` are now extension properties.** They behave the same, but they must be imported.

| | Code |
|---|---|
| Before | `group("Api") { title = "API" }` (no import) |
| After | `import me.tbsten.katachi.dsl.title`, then the same code. `import me.tbsten.katachi.dsl.*` also works |

**Glob matching.** A path with an empty segment (`src//Foo.kt`, `/Foo.kt`, `src/`) no longer matches any glob pattern, and the root module `":"` keeps matching `":**"`. No migration is needed unless a definition relied on empty segments.

**Removed:** the published install script `katachi-install.sh` and the `install/` entry page. Install with Homebrew / Scoop or the Gradle setup instead. See: [Your first architecture definition](https://tbsten.github.io/katachi/get-started/first-architecture/)

</details>

<details>
<summary>Also (not user-facing or minor) (5)</summary>

- Docs site: per-page OG images, `lastmod` in the sitemap, `noindex` for old versions and `/dev/`, `/api-docs/` description and canonical, one `h1` on the top page, the version notice only on the in-development version, v0.4 snapshot added to the version switcher
- Docs: install steps for Windows / Linux, README CLI install (Homebrew / Scoop), "AI Agent" renamed to "AI Assistant"
- Skill: `skills/katachi` gained a "decide and write constraints" step (3-4), a group-tree review step, and Scoop guidance
- Samples (`android`, `kmp`, `jvm`) use `katachiDefinition()` and `.count()`
- Internal: Kotlin files and specs split to 200 lines or fewer, katachi's own architecture-test redefined (impact components, `diffWeight`, `reviewLevel`), PR template and `pr.py`, CI (`cli-smoke`, review labels), IDE plugin test and `verifyPreview` stability fixes, build scripts tidied (Gradle best practices)

</details>
