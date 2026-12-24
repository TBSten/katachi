---
name: katachi
description: Install katachi (architecture checks for Kotlin/Gradle projects, written as an architecture { } definition) into a project, add to or update an existing definition, upgrade katachi, or fix katachi violations. Use whenever the user asks to install, set up or try katachi ("add katachi to this project", "katachi を導入して"), to change the architecture definition (a new Role, moved files or modules, a new rule, ProjectArchitecture.kt), to upgrade katachi, or when the katachi check (`:architecture-test:test`) fails with violations such as [UnexpectedFile] ("katachi のテストが落ちた"). Use it instead of writing a definition from memory, because the steps run the katachi command and read the documentation for the exact API.
---

# katachi

[katachi](https://tbsten.github.io/katachi) checks that a Kotlin / Gradle project follows its architecture. The architecture is written in Kotlin as an `architecture { }` definition: **Roles** (one kind of file each, with a `layout { }` saying where its files go and, optionally, constraints on their contents) bundled into **groups**. A test in a dedicated Gradle module, the **verification module**, checks every file in the repository against it. katachi is deny by default: a file that no Role declares is a violation.

## Which reference to read

First find out whether katachi is already set up: look for a Gradle module whose `build.gradle.kts` applies the `me.tbsten.katachi` plugin and has `katachi { architecture = "..." }` (usually `architecture-test/`). Then look for a setup that stopped half way: a working directory with a `check-list.html` (usually `.local/install-katachi/`, `.tmp/install-katachi/`, `tmp/install-katachi/` or `.scratch/install-katachi/`). The verification module exists from step 2 on, so it alone does not tell you that the setup is finished.

| Situation | Read |
|---|---|
| A working directory with a `check-list.html` is there and its items of steps 0 to 5 are not all done (step 6 is optional and does not count), or the user asks for one of 6-A to 6-D after the setup | [references/setup/README.md](references/setup/README.md) (go on from where the checklist stops) |
| katachi is not in the project yet | [references/setup/README.md](references/setup/README.md) |
| katachi is set up, and the definition has to follow the project: a new kind of file, a moved or renamed module or package, a new rule, a katachi upgrade | [references/add-and-update/README.md](references/add-and-update/README.md) |
| The check fails (on CI or locally) and you have to decide what to fix | [references/fix-violations/README.md](references/fix-violations/README.md) |
| You only have to run the check, read its result or compare two runs | [references/run-the-check/README.md](references/run-the-check/README.md) |
| The changes are to be committed or opened as pull requests, and the existing code changed too | [references/two-pull-requests/README.md](references/two-pull-requests/README.md) |

Read only the reference that fits, and inside it only the files it points you to. Do not load everything at once.

## Common rules

- **Reply to the user in their language.** These references are in English; the user may not be.
- **Ask, do not decide, when the answer depends on the team.** Whether a file is in the wrong place or the definition is out of date, whether to add something to `.gitignore`, whether to fix existing code: put it in front of the user.
- **Do not edit `.gitignore` yourself.** Suggest the line.
- **Do not rewrite existing source code to satisfy the definition** without the user's consent. The definition describes the project; changing the project is a separate decision.
- **Two pull requests, not one.** When the existing code had to change, the pull requests are (1) one that only fixes the existing code and (2) one that adds or changes katachi. Keep the fixes in their own commits as you work, and see [references/two-pull-requests/README.md](references/two-pull-requests/README.md).
- **Do not rewrite what `katachi scaffold` generated**: the verification module's `build.gradle.kts`, the `include(...)` in the settings file, the aliases in `gradle/libs.versions.toml`, the Kotlin plugin line in the root build file. The exceptions are a katachi version bump ([references/add-and-update/upgrade-katachi.md](references/add-and-update/upgrade-katachi.md)) and `processors { }` in `katachi { }` once the user agrees (setup 6-C; the templates in 6-D need no change there).
- **Do not guess an API.** Read the documentation (below) or the API reference. An API that is not in the documentation does not exist because a similar name does.
- **Do not silence a violation by loosening the definition.** No catch-all Role (`anyFile()`, `"**" / "*.kt".file()` with nothing else), no line added to whichever Role is nearest. A file belongs to the Role whose `summary` describes it, or to a new Role.
- **Keep one Role = one kind of file.** If a Role's `summary` cannot describe every file it holds in one sentence, split it (setup 3-2, "One Role = one kind of file").

## Keep the main context clean

A setup reads a lot (the project's documents, its code, katachi's documentation, logs), and a main agent that reads it all itself has used a large part of its context before step 3. Reading a lot is fine; **reading it in the main context is the problem.** Where subagents are available (the Agent / Task tool), send the reading, searching and scanning to subagents and take only the conclusions back. What stays in the main context is what only it can do: talking to the user, deciding, and editing the definition, the checklist and the report.

| Send to a subagent | Keep in the main context |
|---|---|
| Reading many files to find something (the project's own documents in 1-1, every module in 1-2, the commits or the PR behind a move) | Reading the few pages the next step needs (the topic pages of 3-1) |
| Looking something up in a large source (the API reference, `llms-full.txt`, the release notes between two versions) | Deciding what the finding means for this project |
| Sorting a long result (a log with dozens of violations, a long `git diff`) into groups | Editing `ProjectArchitecture.kt`, the checklist and the report |

**Brief a subagent like a colleague who has seen none of this.** The brief is all it has:

- The goal, in one or two sentences, and what the main agent will do with the answer.
- Where to look, as absolute paths (the project root, the working directory), and what to skip (`build/`, generated code, vendored directories).
- **The shape and the size of the answer**: a table or JSON with named fields, at most about 40 lines, every item with the path (and line) it came from. Ask for digests, not copies: no file contents, no whole logs.
- That it only reads. It does not edit the project, run `git` commands that change anything, or write the checklist or the report (the main agent does, 0-3). The one exception is 6-A, which gives each subagent its own directory.

Give the subagents of a step that do not depend on each other (one per module, say) in a single turn, so that they run side by side. Read what comes back as a claim, not as a fact: open the one or two paths that the decision rests on before you write it into the definition.

**Never read these whole in the main context**, subagents or not: `check-list.html` (about 200 KB; the JSON blocks only, 0-3), `llms-full.txt` (cut out one page, 3-1), a Gradle log (`grep` it, run-the-check), and the output of `git ls-files` or `git diff` of a big project (count first, then look at the part you need). Without subagents, the same rule means reading excerpts (`grep`, `sed -n 'a,bp'`) instead of whole files.

Which steps this saves most in, and what to ask for, is listed where each step is: the table in [references/setup/README.md](references/setup/README.md) for the setup, and a "Context" note in [run-the-check](references/run-the-check/README.md), [fix-violations](references/fix-violations/README.md), [follow-a-move](references/add-and-update/follow-a-move.md) and [upgrade-katachi](references/add-and-update/upgrade-katachi.md).

## Where things are in the user's project

```
<project root>/
├── architecture-test/                  the verification module (its path can differ; it is recorded as moduleDir)
│   ├── build.gradle.kts                generated by scaffold
│   └── src/test/kotlin/<package>/test/architecture/
│       ├── ProjectArchitecture.kt      val projectArchitecture = architecture { … } (keep its name and package:
│       │                               katachi { architecture = "<package>.test.architecture.projectArchitecture" } points at it)
│       ├── ProjectArchitectureTest.kt  calls projectArchitecture.assert(FileConstraintCheck())
│       │                               (a plain assert() when scaffold ran with --no-konsist)
│       └── <group>/<Role>Role.kt …     the split definition, one Role or group per file (naming: setup 3-3)
└── tmp/install-katachi/                the working directory of the setup (or inside an already-ignored directory)
    ├── check-list.html                 the setup's checklist, with the codebase report from setup step 1 below it
    │                                   (two JSON blocks inside, checklist and report; setup 0-3 says how to edit them)
    └── tmp/                            logs, fetched documentation, notes; without Homebrew or Scoop also katachi.main.kts;
                                        katachi-command.txt when katachi runs as a script or needs a JAVA_HOME= prefix
                                        (how to run katachi: setup 0-1)
```

The working directory is only for the setup and is ignored by git, so it may be gone later. Nothing below needs it: the logs of the check are kept in `build/katachi/` of the project root.

| What | Command |
|---|---|
| Run the check, and compare two runs (before and after a change to the definition) | `./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all > build/katachi/test-<name>.log 2>&1`, then read and compare the logs as [references/run-the-check/README.md](references/run-the-check/README.md) says |
| Find Roles that hold different kinds of files, hand-written Gradle Roles, flat groups, groups whose Roles share a word, Role and group names that start lowercase | `katachi lint` |
| Generate a page per Role | `./gradlew :architecture-test:katachiDocs` |
| Generate a file from a Role's `.template { }` | `./gradlew :architecture-test:katachiTemplate --arg template=<Group.Role> --arg <name>=<value>` |
| Generate the files of a template set (several Roles' templates written together by one `"Name".templateSet { }`) | `./gradlew :architecture-test:katachiTemplate --arg template=<Group.Set> --arg <name>=<value>` |

Read `:architecture-test` as the verification module's Gradle path when it is somewhere else.

## Documentation

| Topic | Page |
|---|---|
| Writing `layout { }` | https://tbsten.github.io/katachi/guides/layout/ |
| Roles and groups | https://tbsten.github.io/katachi/guides/role/ |
| The basic API | https://tbsten.github.io/katachi/guides/basic-api/ |
| Constraints on contents (`ktFileContent { }`) | https://tbsten.github.io/katachi/guides/kt-file-content/ |
| Baseline (tolerate existing violations) | https://tbsten.github.io/katachi/guides/baseline/ |
| Document generation | https://tbsten.github.io/katachi/guides/document-generation/ |
| Code generation from templates | https://tbsten.github.io/katachi/guides/generate-code-from-template/ |
| Gradle files, `buildSrc` and `includeBuild` | https://tbsten.github.io/katachi/recipes/gradle/ |

The pages to read are listed in 3-1 (references/setup/step3/3-1-fetch-docs.md), with the recipes for other tools. Fetch a page's Markdown version, its URL with the trailing `/` replaced by `.md` (https://tbsten.github.io/katachi/guides/layout.md): the same text at a fraction of the HTML's size. https://tbsten.github.io/katachi/llms.txt only links the site's text versions (it does not list the pages). The whole site in one file is https://tbsten.github.io/katachi/llms-full.txt; do not read it whole, cut out the page you need (3-1 says where a page starts: a `# ` heading inside a code block is not one). For signatures, read the API reference: https://tbsten.github.io/katachi/api-docs/llms.txt, and the Markdown version of one API's page (its HTML URL with `.md` appended).

`capture()`, `fileConstraint`, `ktFileContent { }`, the blocks for other formats (`jsonFileContent { }`, `jsonFileSchema(…)`, `yamlFileContent { }`, `yamlFileSchema(…)`, `xmlFileContent { }`, `markdownFileContent { }`), `.template { }`, `templateSet { }` and `baseline()` are experimental: a file that uses one starts with `@file:OptIn(ExperimentalKatachiApi::class)` and `import me.tbsten.katachi.ExperimentalKatachiApi`.
