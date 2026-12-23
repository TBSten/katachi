### 1-2. Scan the codebase and fill in the report

Answer the following three questions.

- What architecture does it use? What characteristics does the project's structure have?
- What elements exist? What kind of code can be written inside each element?
- What does the app use for its package name?

Write the report's JSON as in 0-3, **section by section, as you figure each one out.** Its `meta` was filled in 0-2.

**`null` and an empty array represent "unfilled."** If `null` or `[]` remains after you've filled things in, that's a spot you haven't investigated yet. The exceptions are `excluded` and `questions`: when you looked and there is nothing to leave out or to ask, `[]` is the answer (0-3). `checklist.py … example report` prints a filled-in example of every section (0-3).

In `modules`, write `path` / `kind` / `responsibility` / `buildFile` for each module. If a module's setup differs from the other modules of the same `kind`, write that in `deviation` (omit it otherwise). The report draws the modules as a tree by `path`, so there is no need to write parents and children separately.

`roles` is the core of this report. The Roles in `architecture { }` are built from here. **One kind of file = one entry**, and you fill in the following. A bundle of different kinds of files — a module, or "the config files at the root" — is not one entry; write it as one entry per kind (in the definition the bundle becomes a group; see "One Role = one kind of file" in 3-2).

| Field | Content |
|---|---|
| `importance` | **An integer from 1 to 5. 5 is the most important.** The priority for inclusion in `architecture { }`. The report is sorted in this order |
| `name` | The element's name (e.g. `ViewModel`) |
| `group` | The group it belongs to. Nest with `.` (e.g. `Feature.Ui`). Each group name is UpperCamelCase, like a Role name. For a Role outside any group, `(root)` |
| `layout` | The placement pattern |
| `naming` | The naming convention |
| `allowed` / `forbidden` | What may be written / what must not be written. One rule per entry: every rule the team would want checked goes here. 3-4 decides how each is checked, which turns the entry from a plain string into `{ "text", "by", "how" }`; write the object right away when you already know |
| `examples` | Paths to real example files |
| `count` | The number of actual instances |

`importance` / `name` / `group` / `layout` / `naming` are **required** (`naming` not for a Role that is one fixed file, such as `README.md`). Step 5 checks that they are filled in.

`appPackage` is the package every module shares (`com.example.app` when the modules are `com.example.app.core`, `com.example.app.feature.…`).

#### Guidelines for listing Role candidates

- **Write Role candidates as a tree of groups.** Nest groups in the order "module → layer → kind", and do not line up 6 or more Roles in one group (if they do, split the group). `katachi lint` warns at the same 6 in step 3
- **The wrapper / `build.gradle.kts` / `settings.gradle.kts` / `gradle.properties` / the version catalog are covered by `gradle()`.** Do not make a Role per kind of module, and do not write them into `roles` (except `buildSrc` and builds added with `includeBuild`). The exception is a constraint you want to put on a build file (that the namespace matches the package, say); record it as a `roles` entry with `constraintOnly: true` and the reason in `note`. In the definition it does not become a Role: write the constraint in a hook such as `gradle { buildScript { } }`. A hook's constraint receives the build files of every module, so to look at one module only, narrow them inside the constraint (the Gradle paragraph under "One Role = one kind of file" in 3-2)
- **Two Roles must not claim the same file** (`[AmbiguousLayout]`). A layout pattern cannot say "every `*.kt` except `*Token.kt`", so split two kinds only when a name pattern or a directory tells them apart (`*Token.kt` and `*Annotation.kt`, or `token/` and `annotation/`). `*` also stands for no text at all: `*Command` takes `Command.kt` too. When the interface `Command.kt` is a kind of its own beside `AddCommand.kt`, write `?*Command` for the others (`?` is one character). If nothing tells them apart, keep them in one Role
- **Give every Role and every group a name of its own in the whole definition** (`CoreTest` and `ServerTest`, not `Test` twice): `katachi lint` takes two of the same name for files that are not split
- **Do not name the README's Role `Readme`.** Its documentation page would differ from the index `README.md` only in case, and `katachiDocs` fails. Use `ProjectReadme`
- **In a project of up to about 150 source files, write each rule as `{ "text", "by", "how" }` from the start,** as the table and the example in [3-4, part 1](../step3/3-4-constraints.md) show: otherwise you write all of them a second time there
- **A rule in `allowed` / `forbidden` is one the documents or the user state, or one every file of the Role already follows.** One you only find sensible goes into `questions`
- **Write down conventions even when detekt, Konsist, Android Lint or the like already checks them.** Whether katachi checks them too is decided in 3-4 ("Do not drop a rule because something else covers it": a convention that belongs to a Role goes into katachi). Read that paragraph before you put a question about it in `questions`
- **What gets `documented = false`:** (1) generated output (build output, committed generated code), (2) build and tool configuration (`.editorconfig`, CI yaml, lint configuration), (3) single-file helpers (README, LICENSE, `.gitignore`). Only Roles that are useful to a reader go into the generated documentation
- **For the Android staples (`AndroidManifest.xml`, `res/`), copy the recipe and adapt it.** Base them on the definition in the Android recipe page (https://tbsten.github.io/katachi/recipes/android-three-layer/)

- `overview.frameworks` of a project that uses none is `["none"]`
- **A tracked file always needs a Role** (or a line in `.gitignore`), also one nobody wants checked: give it a Role with `documented = false`, or `ignore()` its directory. `excluded` is for what the report leaves out on purpose, such as a directory you `ignore()`, with the reason
- **Start from every tracked file, not from the Kotlin ones**: SQL, YAML, scripts, resources and the source sets besides `main` / `commonMain` are what a first run usually finds missing. The kinds, with their counts:

  ```sh
  git ls-files | grep -v '^gradle/wrapper/' | sed -E 's#[^/]*(\.[^./]+)$#*\1#' | sort | uniq -c
  ```

- **A directory the documents call frozen** gets a Role that lists its files by name, so that a new one there fails
- **Two names for one kind** (`*StoreImpl` and `Db*Store`), with no document that settles it: accept both now, and make it a question. A recommendation of yours must not turn code red that no written rule forbids
- **Declare the kinds of files that exist, and the ones the documents describe.** A kind you only expect (tests of use cases, when there are none yet) is a question, not a Role

#### Review the tree of groups

Once every candidate is listed, **read the `group` column as a tree before you mark 1-2 done, and regroup it.** Splitting only "when 8 pile up" is not enough: a group of five can read badly too. A tree that is hard to read is the thing people complain about most in a definition, so check each group against these five questions and fix `group` (and `name`, when a word moves into a group) in the report.

1. **Are 6 or more Roles directly in one group?** A reader cannot tell which one to look at. Pull a cluster into a group of its own (`lint` warns at 6 too)
2. **Are two axes mixed on one level?** If a layer (`Ui` / `Domain` / `Data`) and a kind (`Test` / `Fixture` / `Config`) sit side by side, push one of them one level down
3. **Do 3 or more Roles start or end with the same word?** `UserTest`, `OrderTest` and `CartTest` are a `Test` group holding `User`, `Order` and `Cart`. Move the shared word into the group's name and drop it from the Role names (`lint` warns at 3). If the word is only a coincidence, or the names are the team's own (`Repository` / `RepositoryImpl`), leave them
4. **Does a reader's question map to one group?** "Which files do I touch to add a screen?" should land on one group (`Screen` = ViewModel + UiState + Route). Gather them as a **group**, never as one Role (3-2)
5. **Can each group be named with one word?** If it takes "and" or a slash, the split is wrong

**Decide the grouping yourself; do not ask the user about it.** Show nothing and put nothing in `questions` for it: they have not read the Roles yet, and the questions are for what changes `layout`. Write what you changed, and why, in the report's `note` of the Roles you moved, so that someone reading the report can see the reason.

**In a project of more than about 150 source files, this task consumes the most context of the whole setup, so give it to subagents where they are available** ([dividing-the-work.md](../dividing-the-work.md): subagents read and draft, the main agent writes). Start one subagent per module (or per top-level directory when the project is one module), all in one turn. Tell each of them: the path to scan, the questions at the top of this section, the fields of a `modules` row and of a `roles` entry (the table above), and that it answers in JSON of that shape, with real example paths, and never writes the report. Do not list the project's files in the main context: ask for the `count` per kind instead (`git ls-files <path> | wc -l`).

Once everything is filled in, mark `1-2` done.

**Put whatever you wrote into the report's `questions` in front of the user now, and get answers.** What belongs here are inconsistencies like "do screen files go directly in the package, or are subpackages allowed too" — **the answer changes how `layout` is written.** Ask after the definition is done and you will be rewriting it. **Do not leave this until after step 3.**

Ask like this. Do not re-list the questions in chat.

1. Once `questions` is written, show the page's URL (`file://<meta.projectRoot>/<meta.workdir>/check-list.html#report-questions`: the absolute path, so it starts with `file:///`; `meta.workdir` alone is relative and makes a broken link) and have the user answer in "4. Questions for you" of the codebase report in the browser and hand the answers back with "Copy all" (paste into the chat) or "Save as JSON". On a Japanese page, call them by the names the page shows: 「4. ユーザに確認したいこと」, 「まとめてコピー」, 「JSON を保存」 (0-3)
2. Copy the entries of the JSON you receive into the report's `answers` (0-3, "Answers")
3. If an answer arrives in chat, write it into `answers` the same way. The id decides the block (`cq…` is the report, `q…` the checklist)

Before going on, count the questions without an entry in `answers`, and tell the user which are still open.

**If the user is away, does not answer, or asked for the questions at the end, do not stop here.** Write the definition for the option you recommend, leave the question open in the report (no entry in `answers`: only the user's own answer goes there), and list it in step 6 with what the definition assumes now. The same goes for the preferences in 1-3.

**Use the app package name identified in this step in step 2.**
