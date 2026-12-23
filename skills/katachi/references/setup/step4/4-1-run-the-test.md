### 4-1. Run the test

Run the check and read its result as [run-the-check](../../run-the-check/README.md) says (`./gradlew :architecture-test:test` with the log kept). With 0 violations the log has `BUILD SUCCESSFUL` and no `Katachi check failed`. If the check passes with warnings (`[AmbiguousLayout]` and the like, which never fail the check), the log has a `Katachi check found N warnings` line and the warnings' headings. Decide whether to fix or keep warnings by the policy in 4-2 as well, and if you keep them, say so in the warning on step 4 (0-3, "Progress").

**Then run what the project's CI runs** (`./gradlew check` or `build`, as in its workflow). A plugin the root build applies to every module (ktlint, spotless, detekt, an API check) now sees the verification module too. Fix what it says about the files you wrote (their formatting, say). If the module has to be left out in the root build file, make that one change, record it in `changedFiles` and tell the user.

With more than about 30 violations, have a subagent sort the log instead of reading it yourself ("When the log is long" in run-the-check).
