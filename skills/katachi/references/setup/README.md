# Setting up katachi

These are the steps to install [katachi](https://tbsten.github.io/katachi) in a Gradle project. You will create an architecture definition that fits the user's codebase, check it, and report back.

**Up to about 2000 source files, read [small-project.md](small-project.md) instead of this page and the step pages:** it is the same setup in one page. This page is for a bigger project, for a setup that stopped half way, and for 6-A to 6-D.

**Begin with `python3 <skill>/scripts/checklist.py start en`, if you have not run it yet** (`ja` for a user who works in Japanese; in the Gradle root directory). It does 0-1 and 0-2: open these two only when it stops, or without Python 3. Then read 0-3 and go on with 1-1.

**Go through the sections in the order of the table below, one step at a time.** Open the files of a step when you reach it, all of them in one read (every read is one more round that sends your whole context again), and none of a later step. Only step 3 is longer than the roughly 25 KB many tools return at once: open its README, 3-1 and 3-2 in one read, and 3-3 and 3-4 in a second. Most sections end by telling you to mark their items done in the checklist (0-3 says how); then open the next row of the table.

**When you go on with a setup that stopped half way,** read 0-3 (how to read and write the checklist) and then the first section that is not done. The sections before it need no second reading: what they decided is in the checklist and the report. If a field a later step uses is empty there (`meta.jvmToolchain`, say), take it from the project.

The steps use the `katachi` command (`brew install tbsten/tap/katachi`) for `doctor`, `scaffold` and `lint`. The check itself is run with `./gradlew` ([run-the-check](../run-the-check/README.md)). Section 0-1 checks that it is there, and says how to run the same thing through the Kotlin command line compiler where there is neither Homebrew nor Scoop. The checklist and the report you fill in are copied from this skill's `assets/` (0-2).

## Sections

| ID | Section | File |
|---|---|---|
| 0 | Preparation | [step0/README.md](step0/README.md) |
| 0-1 | Get all permissions up front | [step0/0-1-permissions.md](step0/0-1-permissions.md) |
| 0-2 | Set up the working directory | [step0/0-2-working-directory.md](step0/0-2-working-directory.md) |
| 0-3 | Reading and writing the checklist and report | [step0/0-3-checklist-and-report.md](step0/0-3-checklist-and-report.md) |
| 1 | Analyze and infer the current project codebase's structure and each component's constraints | [step1/README.md](step1/README.md) |
| 1-1 | Read the project's own documentation first | [step1/1-1-read-project-docs.md](step1/1-1-read-project-docs.md) |
| 1-2 | Scan the codebase and fill in the report | [step1/1-2-fill-the-report.md](step1/1-2-fill-the-report.md) |
| 1-3 | Decide the writing preferences | [step1/1-3-writing-preferences.md](step1/1-3-writing-preferences.md) |
| 2 | Create the verification module | [step2/README.md](step2/README.md) |
| 2-1 | Run scaffold | [step2/2-1-scaffold.md](step2/2-1-scaffold.md) |
| 2-2 | Run once with an empty definition | [step2/2-2-empty-definition.md](step2/2-2-empty-definition.md) |
| 3 | Write the architecture { } definition | [step3/README.md](step3/README.md) |
| 3-1 | Read the documentation by topic | [step3/3-1-fetch-docs.md](step3/3-1-fetch-docs.md) |
| 3-2 | Write the definition | [step3/3-2-write-the-definition.md](step3/3-2-write-the-definition.md) |
| 3-3 | Refactor the definition | [step3/3-3-refactor.md](step3/3-3-refactor.md) |
| 3-4 | Decide and write the constraints on contents | [step3/3-4-constraints.md](step3/3-4-constraints.md) |
| 4 | Verify | [step4/README.md](step4/README.md) |
| 4-1 | Run the test | [step4/4-1-run-the-test.md](step4/4-1-run-the-test.md) |
| 4-2 | How to handle errors | [step4/4-2-handle-errors.md](step4/4-2-handle-errors.md) |
| 4-3 | Generate the documentation | [step4/4-3-generate-docs.md](step4/4-3-generate-docs.md) |
| 5 | Review the checklist | [step5/README.md](step5/README.md) |
| 6 | Report the result to the user | [step6/README.md](step6/README.md) |
| 6-0 | Fix the definition after review | [step6/6-0-fix-after-review.md](step6/6-0-fix-after-review.md) |
| 6-A | (After reporting in 6) Confirm the installation worked | [step6/6-A-confirm-the-installation.md](step6/6-A-confirm-the-installation.md) |
| 6-B | (After reporting in 6) If asked to set up CI | [step6/6-B-ci.md](step6/6-B-ci.md) |
| 6-C | (After reporting in 6) Set up documentation generation | [step6/6-C-documentation-generation.md](step6/6-C-documentation-generation.md) |
| 6-D | (After reporting in 6) Set up code generation from templates | [step6/6-D-templates.md](step6/6-D-templates.md) |

In the checklist, 6-A to 6-D are 6-1 to 6-4. They stay open until that section itself is done, also when you recorded a proposal for it.

**In a project of more than about 2000 source files, where subagents are available,** read [dividing-the-work.md](dividing-the-work.md) before step 1: which reading goes to subagents, and what comes back. In a smaller one, do everything yourself.
