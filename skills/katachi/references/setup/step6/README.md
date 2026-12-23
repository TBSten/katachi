## 6. Report the result to the user

Write your message to the user from the two blocks of `check-list.html` (the checklist and the codebase report), in the user's language, in the shape below. Take every number from the JSON; do not count from memory. A number is the count of entries in that array: one entry in `violations` that covers two files is 1 (its `location` says which files).

In the links, `<project root>` is the checklist's `meta.projectRoot`, an absolute path, so a link starts with three slashes (`file:///Users/me/dev/example-app/.local/install-katachi/check-list.html`). `meta.workdir` alone is relative to it: `file://.local/install-katachi/…` is a broken link (`.local` is read as a host name).

#### First — record template proposals, if there are any

katachi can generate files from a Role's template. When the project has a Role with 5 or more files of one shape (UseCase, ViewModel, Repository, …), record up to three proposals as [propose-templates.md](../propose-templates.md) says. Otherwise go on to the report.

#### The report

**If an item of steps 0 to 5 is not done**, say so and stop there:

```
❌ Could not set up katachi

Unfinished items:
- <id> <label>            (every item that is not done)

Resume:
  Working directory: file://<project root>/<meta.workdir>
  Done: <the ids that are done>
  Next section: <the section of the first item not done, from the table in references/setup/README.md>
  Definition: file://<project root>/<meta.moduleDir>/src/test/kotlin (or "not yet" before scaffold)
  Questions: report answered <n> / unanswered <n>, checklist answered <n> / unanswered <n>

Check list:
file://<project root>/<meta.workdir>/check-list.html
```

**Otherwise**, report what was done. Start with ⚠️ when the checklist's `violations` is not empty, ✅ when it is:

```
✅ Set up katachi

**The generated code needs your review.** Please check what it contains.

- Check list: file://<project root>/<meta.workdir>/check-list.html
- Codebase report: file://<project root>/<meta.workdir>/check-list.html#codebase-report
- `:architecture-test:test` result: ✅ All green  (or: ⚠️ architecture violations left: <number of entries in violations>)
- Rules now enforced: <number of `ktFileContent`, `konsist` and `fileConstraint` constraints>, every one seen to fail
    - <Role or build files>: <the constraint, in a few words>
- Questions for you (check list): answered <n> / unanswered <n>
    - <id> <question> → recommended: <recommendation>        (each unanswered one)
- Inconsistencies in the codebase (report): answered <n> / unanswered <n>
    - <id> <question> → recommended: <recommendation>
- Changed files: <number of entries in changedFiles>
- Next action:
    - **Review** ProjectArchitecture.kt under file://<project root>/<meta.moduleDir>/
    - Run one real implementation task and confirm that the definition works            (6-A, unless 6-1 is done)
    - Add `:architecture-test:test` to CI                                                (6-B, unless 6-2 is done or CI already runs it, see below)
    - Open the changes as two pull requests: the fixes to existing code, then katachi    (only when you changed existing sources or tests, 4-2)
    - You can set up documentation generation (`./gradlew :architecture-test:katachiDocs`) (6-C, unless 6-3 is done)
    - You can set up code generation from templates. Suggestions: <n>
        - <role>: <files> (parameters: <params>)                                         (6-D, only when templates is not empty)
        - <set>: <members, joined by +> (parameters: <params>)                           (6-D, only when templateSets is not empty)

Resume:
  Working directory: file://<project root>/<meta.workdir>
  Done: <the ids that are done>
  Next section (pick the one the user asked for):
    - Fix what the review pointed out: 6-0
    - <each of 6-A to 6-D not done yet, with its title>
```

**CI that runs `./gradlew test`, `check` or `build` for the whole project already runs the check**, because the verification module is part of it: say that instead of proposing 6-B (and that CI turns red if violations are left). A CI that names tasks (`./gradlew jvmTest :server:test`, usual with Kotlin Multiplatform) does not: propose 6-B, and say that nothing enforces the definition until then.

When the user was away, add one line per decision you took for them (1-2, 1-3): what you chose, and that it is easy to change.

Leave out a "Questions" line when that block has no questions. Leave out the "two pull requests" line when you changed no existing source or test file; then the katachi pull request is the only one. When the user asks you to commit or open the pull requests, follow [../../two-pull-requests/README.md](../../two-pull-requests/README.md). Mention the steps that carry a `warning` under the result line.

**For the unanswered questions, ask the user to answer them**: show the URL of the page (`file://<project root>/<meta.workdir>/check-list.html`; the report's questions, ids starting with `cq`, are at `#report-questions`, the checklist's, ids starting with `q`, at `#questions`), and have them answered in the browser ("Copy all" or "Save as JSON" in the menu at the bottom right; on a Japanese page 「まとめてコピー」 or 「JSON を保存」), or in chat. Write what comes back into `answers` (0-3, "Answers").

> **The session may end here.** The next session finds the working directory (the directory with `check-list.html` below the project root), reads the checklist's JSON, and goes on from there: from the first item that is not done, or, once step 5 is done, from what the user asks for (6-0, or one of 6-A to 6-D). The sections are in the table in `references/setup/README.md`. The previous session's results are in the checklist and the report; if `tmp/katachi-command.txt` is there, run katachi the way it says, and put a `JAVA_HOME=<path>` it starts with in front of `./gradlew` too (0-1). Do not rely on the conversation's memory.
