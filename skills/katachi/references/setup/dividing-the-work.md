# Dividing the work between the main agent and subagents

This is for a project of more than about 150 source files. A main agent that reads it all itself has used a large part of its context before step 3 (the rules for briefing a subagent, and what never to read whole, are under "Keep the main context clean" in [SKILL.md](../../SKILL.md)): where subagents are available, split the work as in the table below. Only the main agent writes the checklist and the report; subagents never do. The one place a subagent writes in the working directory is its own `<workdir>/tmp/verify/<name>/` in 6-A.

| Section | Main agent | Delegated to subagents | What the main agent receives |
|---|---|---|---|
| 0-1, 0-2 | Everything (the checks are short commands; read the JSON blocks of `check-list.html`, never the whole file, 0-3) | — | — |
| 1-1 | Deciding what each rule and disagreement means; the report's `questions` | Reading the project's own documents: `README`, `CONTRIBUTING`, `docs/`, ADRs, `CLAUDE.md` / `AGENTS.md`, the README of each module. One subagent per group of documents when there are many | A digest: the team's vocabulary, its deliberate rules, the architecture's name and reasons, and where a document and the code disagree. Each item with its file (and line), at most about 40 lines |
| 1-2 | Writing the report's JSON (one writer); the review of the group tree | Scanning the codebase and drafting Role candidates, **one subagent per module or top-level directory**, side by side; also counting files per kind (`git ls-files` of a big project is never listed in the main context) | JSON per section (subagents do not write): `modules` rows, `roles` candidates with `layout`, `naming`, `count` and `examples`, `excluded` candidates |
| 1-3, 2 | Everything | — | — |
| 3-1 | Reading the topic pages | Finding the relevant API in the API reference; reading a recipe page for another tool (git, github, ai-agent, detekt, ktlint) or cutting a page out of `llms-full.txt` | Signatures and examples only; for a recipe, the Role it defines and the lines to copy |
| 3-2, 3-3, 3-4 | Editing the definition and running the check | A rule that needs a look at many files before you can write it (does every ViewModel really follow it? which files break it?) | The files that do not follow the rule, at most 10 paths, and the pattern that tells them apart |
| 4 | Deciding to fix or to leave; the checklist's `violations` and `questions` | Sorting the log when it holds more than about 30 violations (run-the-check says how) | Counts per kind and per directory, with 3 sample paths each |
| 5 | Everything | — | — |
| 6-A | Choosing the task and judging the result | Implementation and verification (one output directory per subagent) | Violation counts and the difference between the logs of the runs |
| 6-B to 6-D | Everything | — | — |
