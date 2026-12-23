### 4-2. How to handle errors

- Attempt to fix errors unrelated to katachi, such as those from Gradle or Java.
- Errors from architecture violations originating in katachi: do not force a fix.
  - For minor ones, fix them yourself as the agent when the fix is on the definition side (a missing `layout { }` line, a Role to split). A fix that changes existing sources or tests needs the user's consent first, even when it is minor (0-1): ask in the checklist's `questions`
    - Do not silence an `[UnexpectedFile]` by adding a line to the `layout { }` of whichever existing Role is nearest. If that Role's `summary` does not describe the file, make a new Role ("One Role = one kind of file" in 3-2)
    - If the fix moves or renames existing sources or tests, also run the project's own tests (the task the project already uses, such as `./gradlew check`). katachi passing says nothing about code the move broke, such as a test that reads a resource by a relative path
    - Commit such a fix on its own, apart from the definition and the verification module: it goes into a separate pull request ([../../two-pull-requests/README.md](../../two-pull-requests/README.md))
  - For ones where the fix is unclear, leave them as is and have the user confirm in a later step
  - Record errors you leave in place in the checklist's `violations` (`violation` / `location` / `whyNotFixed` / `suggestion`).
  - Put anything you want the user to decide into **the checklist's** `questions` (ids `q1`, `q2`, …; fields in 0-3). The report also has an array with the same name, but that one is for "inconsistencies in the codebase" noticed during step 1 — its purpose is different.

Even if more than 10 violations are left, the log holds all of them when the check runs with `-Dkatachi.maxViolations=all` ([run-the-check](../../run-the-check/README.md)). There is no need to write `maxViolations` in the test code.

**If many violations remain and the user wants to "tolerate what is there now and fail only on new ones", you can propose the baseline.** Ask in `questions` before putting it in, unless the user already asked for it. How: "Tolerating what is there now" in [fix-violations](../../fix-violations/README.md).

Write the tolerated violations in `violations` too. Putting them in the baseline file does not make them go away.

If you left violations in place, put one line about what was left in the warning on step 4.
