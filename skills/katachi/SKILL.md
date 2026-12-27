---
name: katachi
description: Install katachi (architecture checks for Kotlin/Gradle projects, written as an architecture { } definition) into a project, add to or update an existing definition, upgrade katachi, or fix katachi violations. Use whenever the user asks to install, set up or try katachi ("add katachi to this project", "katachi を導入して"), to change the architecture definition (a new Role, moved files or modules, a new rule, ProjectArchitecture.kt), to generate files from a Role's template, to upgrade katachi, or when the katachi check (`:architecture-test:test`) fails with violations such as [UnexpectedFile] ("katachi のテストが落ちた"). Use it instead of writing a definition from memory, because the steps run the katachi command and read the documentation for the exact API.
---

# katachi

katachi checks every file of a Kotlin / Gradle project against an `architecture { }` definition: **Roles** (one kind of file each: where it goes, and what it may contain) in **groups**. A test in a Gradle module of its own, the **verification module**, runs it. A file no Role declares is a violation.

## Which reference to read

| Situation | Read |
|---|---|
| Not set up yet: no build file of the project applies the `me.tbsten.katachi` plugin (where one does, this row is not yours). It needs Kotlin 2.2, Gradle 7.6.3 and JDK 17, or later | In the Gradle root directory, run `python3 <this skill's directory>/scripts/checklist.py start en` (`ja` for a user who writes in Japanese). Its output starts and ends with the one page to read: [references/setup/small-project.md](references/setup/small-project.md) up to about 2000 source files, [references/setup/README.md](references/setup/README.md) above. Without Python 3: read the second |
| A setup stopped half way: a `check-list.html` in `.local/`, `.tmp/`, `tmp/` or `.scratch/install-katachi/` has open items in steps 0 to 5 (the one in this skill's `assets/` is the empty template) | The same command: it starts nothing anew, and names the page to go on with |
| After a setup, the user asks to try it on a task, for CI or for generated documentation | In `references/setup/step6/`: [6-A](references/setup/step6/6-A-confirm-the-installation.md), [6-B](references/setup/step6/6-B-ci.md), [6-C](references/setup/step6/6-C-documentation-generation.md) |
| The user hands back answers or comments copied from `check-list.html` | [references/setup/answers-and-feedback.md](references/setup/answers-and-feedback.md) |
| The definition has to follow a change of the project that you were told of: a new kind of file, a move, a new rule, a katachi upgrade, templates. Also when the check fails since that change: if the message names what changed (a new `analytics/` package, a moved folder), this is the row, and the fix-violations page below is not needed | [references/add-and-update/README.md](references/add-and-update/README.md) |
| The check fails and nobody said what changed, and it is to be fixed ("katachi のテストが落ちた") | [references/fix-violations/README.md](references/fix-violations/README.md) |
| The check should fail only on new violations (a baseline) | [references/fix-violations/baseline.md](references/fix-violations/baseline.md) |
| Commits or pull requests, when existing code changed too | [references/two-pull-requests/README.md](references/two-pull-requests/README.md) |
| Only say what the check finds, and change nothing | [references/run-the-check/README.md](references/run-the-check/README.md) |

**Read only the reference that fits, and in it only the pages your case needs.** Open a page by its path; never `cat` or search a whole directory of this skill. What you read stays in your context and is sent again with every step: combine commands, take excerpts (`grep`, `sed -n`), and keep long output in a file. Never print these whole: `check-list.html` (200 KB; `scripts/checklist.py` reads it), a Gradle log, `llms-full.txt`, the file list of a big project.

Above about 2000 source files or 30 violations, and where subagents are available, let them do the wide reading: [references/setup/dividing-the-work.md](references/setup/dividing-the-work.md). Below that, one costs more than it saves.

## Common rules

- **Reply in the user's language.**
- **Ask when the answer depends on the team**: is the file in the wrong place or the definition out of date, does something go into `.gitignore`, is existing code to be fixed. The project's own documents (`AGENTS.md`, `CONTRIBUTING`, ADRs) answer for the team where they can.
- **When nobody is there to answer**, go on. In the definition, take the option you recommend and list it in the final message as a question. What is not yours to change (existing code you were not asked to fix, `.gitignore`, a baseline or a looser rule), leave as it is and list.
- **Change only what the request needs.** "Fix the violations" covers a fix that a written rule or the other files leave no doubt about, not a redesign. Do not edit `.gitignore` or the project's documents: suggest the line.
- **Do not edit what `katachi scaffold` generated** (the module's `build.gradle.kts`, its lines in the settings file, the version catalog and the root build file), except for a version bump, a missing `repositories { }`, and `processors { }` the user agreed to. The definition files are yours.
- **Never silence a violation by loosening the definition**: no catch-all Role, no line in the nearest Role whose `summary` does not describe the file, no "Allow it" from `How to fix:` while the rule still stands. One Role = one kind of file.
- **Do not guess an API.** If the reference does not show it, look it up (below).
- **A file that proves that a check fires**: write it, run the check, delete it by name, each in a command of its own (some agents refuse all three in one). At the end `git status --short` shows only what you meant to leave.
- **Always end with a final message, also when you had to stop**: what is done, what is not, the command that was refused. Unfinished is never "set up"; after a setup, `scripts/checklist.py <the setup's check-list.html> left` tells, not a green check.

## Commands

`:architecture-test` is the usual Gradle path of the verification module. Run the check with:

```sh
mkdir -p build/katachi; ./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all > build/katachi/test-<name>.log 2>&1
```

| Command | What it does |
|---|---|
| `katachi lint` | Advice on the definition (Roles that mix kinds, flat groups, names). Runs Gradle; exits 0 whatever it finds |
| `./gradlew :architecture-test:katachiDocs` | A page for each Role |
| `./gradlew :architecture-test:katachiTemplate --arg template=<Group.Role or Group.Set> --arg <name>=<value>` | Files from a template, or from a template set |

In a sandbox without localhost, Gradle and `katachi lint` need the permission that lifts it. `KATACHI_LANG=en` in front of `katachi` for a user who does not read Japanese, when there is no checklist to take the language from.

The definition: `architecture-test/src/test/kotlin/<package>/test/architecture/`, `ProjectArchitecture.kt` and a file for each group and Role.

## Documentation

Guides: `https://tbsten.github.io/katachi/guides/<page>.md`, with `layout`, `role`, `basic-api`, `kt-file-content`, `baseline`, `document-generation`, `generate-code-from-template`. Gradle files: https://tbsten.github.io/katachi/recipes/gradle.md . Always the `.md` version, not the HTML. Signatures: `grep` the name in https://tbsten.github.io/katachi/api-docs/katachi/llms.txt or https://tbsten.github.io/katachi/api-docs/katachi-konsist/llms.txt .

`capture()`, `fileConstraint`, `ktFileContent { }`, the blocks for other formats (`jsonFileContent { }`, `jsonFileSchema(…)`, `yamlFileContent { }`, `yamlFileSchema(…)`, `xmlFileContent { }`, `markdownFileContent { }`), `.template { }`, `templateSet { }` and `baseline()` are experimental: a file that uses one starts with `@file:OptIn(ExperimentalKatachiApi::class)` and `import me.tbsten.katachi.ExperimentalKatachiApi`.
