# Setting up katachi

These are the steps to install [katachi](https://tbsten.github.io/katachi) in a Gradle project. You will create an architecture definition that fits the user's codebase, check it, and report back.

**Read one section at a time, in the order of the table below.** Open a section's file only when you reach it. Most sections end by telling you to mark their items done in the checklist (0-3 says how); then open the next row of the table.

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

In the checklist, 6-A to 6-D are 6-1 to 6-4.

## Dividing the work between the main agent and subagents

The setup reads a lot, and a main agent that reads it all itself has used a large part of its context before step 3 (the rules for briefing a subagent, and what never to read whole, are under "Keep the main context clean" in [SKILL.md](../../SKILL.md)). Where subagents are available, split the work as in the table below. Only the main agent writes the checklist and the report; subagents never do. The one place a subagent writes in the working directory is its own `<workdir>/tmp/verify/<name>/` in 6-A.

| Section | Main agent | Delegated to subagents | What the main agent receives |
|---|---|---|---|
| 0-1, 0-2 | Everything (the checks are short commands; read the JSON blocks of `check-list.html`, never the whole file, 0-3) | — | — |
| 1-1 | Deciding what each rule and disagreement means; the report's `questions` | Reading the project's own documents: `README`, `CONTRIBUTING`, `docs/`, ADRs, `CLAUDE.md` / `AGENTS.md`, the README of each module. One subagent per group of documents when there are many | A digest: the team's vocabulary, its deliberate rules, the architecture's name and reasons, and where a document and the code disagree. Each item with its file (and line), at most about 40 lines |
| 1-2 | Writing the report's JSON (one writer); the review of the group tree | Scanning the codebase and drafting Role candidates, **one subagent per module or top-level directory**, side by side; also counting files per kind (`git ls-files` of a big project is never listed in the main context) | JSON per section (subagents do not write): `modules` rows, `roles` candidates with `layout`, `naming`, `count` and `examples`, `excluded` candidates |
| 1-3, 2 | Everything | — | — |
| 3-1 | Reading the topic pages (the first three, and `kt-file-content` before 3-4) | Finding the relevant API in the API reference; reading a recipe page for another tool (git, github, ai-agent, detekt, ktlint) or cutting a page out of `llms-full.txt` | Signatures and examples only; for a recipe, the Role it defines and the lines to copy |
| 3-2, 3-3, 3-4 | Editing the definition and running the check | A rule that needs a look at many files before you can write it (does every ViewModel really follow it? which files break it?) | The files that do not follow the rule, at most 10 paths, and the pattern that tells them apart |
| 4 | Deciding to fix or to leave; the checklist's `violations` and `questions` | Sorting the log when it holds more than about 30 violations (run-the-check says how) | Counts per kind and per directory, with 3 sample paths each |
| 5 | Everything | — | — |
| 6-A | Choosing the task and judging the result | Implementation and verification (one output directory per subagent) | Violation counts and the difference between the logs of the runs |
| 6-B to 6-D | Everything | — | — |
