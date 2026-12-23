---
name: katachi
description: Install katachi (architecture checks for Kotlin/Gradle projects, written as an architecture { } definition) into a project, add to or update an existing definition, upgrade katachi, or fix katachi violations. Use whenever the user asks to install, set up or try katachi ("add katachi to this project", "katachi を導入して"), to change the architecture definition (a new Role, moved files or modules, a new rule, ProjectArchitecture.kt), to generate files from a Role's template, to upgrade katachi, or when the katachi check (`:architecture-test:test`) fails with violations such as [UnexpectedFile] ("katachi のテストが落ちた"). Use it instead of writing a definition from memory, because the steps run the katachi command and read the documentation for the exact API.
---

# katachi

[katachi](https://tbsten.github.io/katachi) checks that a Kotlin / Gradle project follows its architecture. The architecture is written in Kotlin as an `architecture { }` definition: **Roles** (one kind of file each, with a `layout { }` saying where its files go and, optionally, constraints on their contents) bundled into **groups**. A test in a dedicated Gradle module, the **verification module**, checks every file in the repository against it. katachi is deny by default: a file that no Role declares is a violation.

## Which reference to read

**Asked only to run the check or to say what fails? Go straight to [run-the-check](references/run-the-check/README.md)**; nothing below is needed for that.

Otherwise, first find out whether katachi is already set up: look for a Gradle module whose `build.gradle.kts` applies the `me.tbsten.katachi` plugin and has `katachi { architecture = "..." }` (usually `architecture-test/`). Then look for a setup that stopped half way: a working directory with a `check-list.html` (usually `.local/install-katachi/`, `.tmp/install-katachi/`, `tmp/install-katachi/` or `.scratch/install-katachi/`; the one in this skill's `assets/` is the empty template). The verification module exists from step 2 on, so it alone does not tell you that the setup is finished.

| Situation | Read |
|---|---|
| A working directory with a `check-list.html` is there and its items of steps 0 to 5 are not all done (step 6 is optional and does not count), or the user asks for one of 6-A to 6-D after the setup | [references/setup/README.md](references/setup/README.md) (go on from where the checklist stops) |
| katachi is not in the project yet (it needs Kotlin 2.2, Gradle 7.6.3 and JDK 17, or later) | [references/setup/README.md](references/setup/README.md) |
| katachi is set up, and the definition has to follow the project: a new kind of file, a moved or renamed module or package, a new rule, a katachi upgrade. Also to generate files from a Role's template, or to add a template | [references/add-and-update/README.md](references/add-and-update/README.md) |
| The check fails (on CI or locally) and you have to decide what to fix (when the user already says that the new files are right, it is the row above) | [references/fix-violations/README.md](references/fix-violations/README.md) |
| The check should pass with the violations that are there now, and fail only on new ones | "Tolerating what is there now" in [references/fix-violations/README.md](references/fix-violations/README.md) |
| You only have to run the check, report its result (without fixing anything) or compare two runs | [references/run-the-check/README.md](references/run-the-check/README.md) |
| The changes are to be committed or opened as pull requests, and the existing code changed too | [references/two-pull-requests/README.md](references/two-pull-requests/README.md) |

Read only the reference that fits, and inside it only the files it points you to. Do not load everything at once.

## Common rules

- **Reply to the user in their language.** These references are in English; the user may not be.
- **Ask, do not decide, when the answer depends on the team.** Whether a file is in the wrong place or the definition is out of date, whether to add something to `.gitignore`, whether to fix existing code: put it in front of the user. The project's own documents (`AGENTS.md`, `CONTRIBUTING`, ADRs) are the team's answer where they have one: look there before you ask.
- **When nobody is there to answer** (the user said so, or the run is not interactive), do not stop and do not guess in silence. Where the choice is in the definition and easy to change later, take the option you recommend, go on, and list it in your final message as a question with what you chose. Where it is not yours to take (existing code the user did not ask you to change, `.gitignore`, a baseline or a looser rule nobody asked for), leave it as it is and list it.
- **Do not edit `.gitignore` yourself.** Suggest the line.
- **Do not rewrite existing source code to satisfy the definition** without the user's consent. The definition describes the project; changing the project is a separate decision. "Fix the violations" is consent for a fix the project's documents or its other files leave no doubt about (a file moved to where its kind goes, an import a written rule forbids); it is not consent for a redesign.
- **Change only what the request needs**: the verification module, what `katachi scaffold` writes, and the fixes you have consent for. The project's documents (`README.md`, `AGENTS.md`, `CLAUDE.md`, `docs/`) are not yours to update: say in the final message which line is out of date.
- **A temporary file that proves a check fires comes and goes in steps of its own**: write it, run the check, delete it by name, each as a separate command (some agents refuse a command that does all three, and the file stays). Before the final message, `git status --short` shows nothing you did not mean to leave.
- **Always end with a final message, also when you had to stop.** A command that is refused or keeps failing: stop there, and say what is done, what is not, the command that was refused, and what the user has to do next. Unfinished work is reported as unfinished, never as set up; before the final message of a setup, `scripts/checklist.py … left` says whether it is finished (a green check does not).
- **Two pull requests, not one.** When the existing code had to change, the pull requests are (1) one that only fixes the existing code and (2) one that adds or changes katachi. When the user asked for commits, keep the fixes in their own as you work, and see [references/two-pull-requests/README.md](references/two-pull-requests/README.md).
- **Do not rewrite what `katachi scaffold` generated**: the verification module's `build.gradle.kts`, the `include(...)` in the settings file, the aliases in `gradle/libs.versions.toml`, the Kotlin plugin line in the root build file. The exceptions are a katachi version bump ([references/add-and-update/upgrade-katachi.md](references/add-and-update/upgrade-katachi.md)) and `processors { }` in `katachi { }` once the user agrees (setup 6-C; the templates in 6-D need no change there). The definition files (`ProjectArchitecture.kt` and everything split out of it) are yours to edit.
- **Do not guess an API.** Read the documentation (below) or the API reference. An API that is not in the documentation does not exist because a similar name does.
- **Do not silence a violation by loosening the definition.** No catch-all Role (`anyFile()`, `"**" / "*.kt".file()` with nothing else), no line added to whichever Role is nearest. The same for a constraint: the "Allow it in ktFileContent { }" a violation prints under `How to fix:` is one option, right only when the rule is what is out of date. A file belongs to the Role whose `summary` describes it, or to a new Role.
- **Keep one Role = one kind of file.** If a Role's `summary` cannot describe every file it holds in one sentence, split it (setup 3-2, "One Role = one kind of file").

## Keep the main context clean

Reading a lot is fine; reading it all in the main context is the problem.

**First look at the size.** A project of up to about 150 source files (images and other resources do not count), one version's release notes, a log of up to about 30 violations, a move of a few dozen files: read it yourself. A subagent costs more than it saves there. Above that, and where subagents are available (the Agent / Task tool), send the reading, searching and sorting to subagents and take only the conclusions back:

| Send to a subagent | Keep in the main context |
|---|---|
| Reading many files to find something (the project's documents in 1-1, every module in 1-2, the commits or the PR behind a move) | Talking to the user, and deciding what a finding means for this project |
| Looking something up in a large source (the API reference, `llms-full.txt`, the release notes of several versions) | Reading the few pages the next step needs (the topic pages of 3-1) |
| Sorting a long log or `git diff` into groups | Editing the definition, the checklist and the report |

**The brief is all a subagent has.** Give it the goal and what you will do with the answer; where to look, as absolute paths, and what to skip (`build/`, generated code); **the shape and the size of the answer** (a table or JSON with named fields, at most about 40 lines, every item with its path, no file contents); and that it only reads (6-A is the one exception). Start the subagents that do not depend on each other in a single turn. What comes back is a claim: open the one or two paths a decision rests on yourself.

**Never read these whole**, subagents or not: `check-list.html` (about 200 KB; 0-3 says how to read the part you need), `llms-full.txt` (cut out one page, 3-1), a Gradle log (`grep` it, run-the-check), and the output of `git ls-files` or `git diff` of a big project (count first).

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
                                        (setup/without-the-katachi-command.md)
```

The working directory is only for the setup and is ignored by git, so it may be gone later (leave it there at the end of a setup: the user reads the page in it, and deletes it when they like). Nothing below needs it: the logs of the check are kept in `build/katachi/` of the project root.

| What | Command |
|---|---|
| Run the check, and compare two runs (before and after a change to the definition) | `mkdir -p build/katachi`, then `./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all > build/katachi/test-<name>.log 2>&1`, then read and compare the logs as [references/run-the-check/README.md](references/run-the-check/README.md) says |
| Find Roles that hold different kinds of files, hand-written Gradle Roles, flat groups, groups whose Roles share a word, Role and group names that start lowercase | `katachi lint` (it runs Gradle, so it needs the same permission as `./gradlew`; it prints advice and exits 0 even when it finds something) |
| Generate a page per Role | `./gradlew :architecture-test:katachiDocs` |
| Generate a file from a Role's `.template { }` | `./gradlew :architecture-test:katachiTemplate --arg template=<Group.Role> --arg <name>=<value>` |
| Generate the files of a template set (several Roles' templates written together by one `"Name".templateSet { }`) | `./gradlew :architecture-test:katachiTemplate --arg template=<Group.Set> --arg <name>=<value>` |

Read `:architecture-test` as the verification module's Gradle path when it is somewhere else.

`katachi` answers in the language of the setup's checklist. Without one it goes by `KATACHI_LANG`, then the locale, and falls back to Japanese: put `KATACHI_LANG=en` in front (`KATACHI_LANG=en katachi lint`) for a user who does not read Japanese. Only `doctor` has a `--lang` option.

## Documentation

The guides are at `https://tbsten.github.io/katachi/guides/<page>.md`: `layout`, `role`, `basic-api`, `kt-file-content` (constraints on contents), `baseline`, `document-generation`, `generate-code-from-template`. Gradle files, `buildSrc` and `includeBuild`: https://tbsten.github.io/katachi/recipes/gradle.md .

The pages to read are listed in 3-1 (references/setup/step3/3-1-fetch-docs.md), with the recipes for other tools. Always fetch the Markdown version of a page, its URL with the trailing `/` replaced by `.md`: the same text at a fraction of the HTML's size. https://tbsten.github.io/katachi/llms.txt only links the site's text versions (it does not list the pages). The whole site in one file is https://tbsten.github.io/katachi/llms-full.txt; do not read it whole, cut out the page you need (3-1 says where a page starts: a `# ` heading inside a code block is not one). For signatures, read the API reference: https://tbsten.github.io/katachi/api-docs/llms.txt, and the Markdown version of one API's page (its HTML URL with `.md` appended).

`capture()`, `fileConstraint`, `ktFileContent { }`, `.template { }`, `templateSet { }` and `baseline()` are experimental: a file that uses one starts with `@file:OptIn(ExperimentalKatachiApi::class)` and `import me.tbsten.katachi.ExperimentalKatachiApi`.
