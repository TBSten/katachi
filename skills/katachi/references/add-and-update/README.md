# Adding to and updating the definition

katachi is set up, and the `architecture { }` definition has to follow the project, without getting any looser than it needs to be. Only when the check fails and nobody said what changed in the project: [../fix-violations/README.md](../fix-violations/README.md) first. When you were told (a new package, a move), step 2 below shows the violations and this page is enough.

## Pick the file for the change

| The change | Read |
|---|---|
| A new kind of file appears (a new layer, a new kind of module, a new tool's config) | [add-a-role.md](add-a-role.md) |
| Files moved: a package or module was renamed, split or merged, a directory was reorganized (not a file you move yourself to where the definition wants it: that needs no page) | [follow-a-move.md](follow-a-move.md) |
| The team wants a rule enforced (what a file may import or declare, a naming rule, a constraint on build files) | [add-a-constraint.md](add-a-constraint.md) |
| Generate new files of an existing Role (or of several Roles at once, with a template set) from a template, or add a template or template set | [use-templates.md](use-templates.md) |
| A newer katachi | [upgrade-katachi.md](upgrade-katachi.md) |

## The loop every change follows

1. **Find the definition.** The verification module is the Gradle module that applies the `me.tbsten.katachi` plugin; the definition is under its `src/test/kotlin/<package>/test/architecture/`. Read the files you are about to change, and follow how the existing ones are split and named. A new file is `<group>/<Role>Role.kt` or `<group>/<Group>Group.kt`, in a package equal to its directory: with `katachiDefinition()` a file of another name is an `[UnexpectedFile]`, and `ProjectArchitecture.kt` may hold only `val projectArchitecture`. The examples in these references are for katachi 0.5.0 and later (`textOf` / `lineOf`, `FileConstraintFailure` from plain values and `katachiDefinition()` are not in 0.4; the version is in `gradle/libs.versions.toml` or that module's build file). If the module is not `architecture-test`, read `:architecture-test` as its Gradle path, and add `--module-dir <its path>` to `katachi lint` when the setup's working directory is gone.
2. **Take the result before the change** (not when fix-violations or an earlier step did, and nothing changed since):

   ```sh
   n=before; mkdir -p build/katachi; ./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all > build/katachi/test-$n.log 2>&1; grep -E '^e: |Katachi check (failed|found)|BUILD|Could not connect|What went wrong' build/katachi/test-$n.log; grep -E '^ *\[[A-Za-z]+\] ' build/katachi/test-$n.log | grep -vE '\[(Incubating|MissingDescription)\]' | sed "s/^ *//; s|file://$PWD/||" | sort > build/katachi/violations-$n.txt; wc -l < build/katachi/violations-$n.txt
   ```

   It prints the result and the number of violations, and keeps their list. `BUILD SUCCESSFUL`: the check passed. `Katachi check failed: N violations`: it ran and failed. `Could not connect to the Gradle daemon`: a sandbox; run it with the permission that lifts it. None of these: the build did not reach the check, which says nothing about the definition; only then open [../run-the-check/README.md](../run-the-check/README.md) (it has the cases, and how to read one violation's paragraph).
3. **Make the smallest change that says what is true now.** Declare the new thing where it belongs; do not widen an existing pattern to swallow it. Write `summary` (one sentence that fits every file of the Role; it is the Role's line in the generated documentation) with a new Role, `description` if there is more to say, and `example()` where the other Roles have one.
4. **Run it again and compare**: the command of 2 with `n=after`, then `diff build/katachi/violations-before.txt build/katachi/violations-after.txt`. Each `<` line (only before) should be a violation you meant to remove, and there should be no `>` line (only after), except the violations a new rule finds in existing code ([add-a-constraint.md](add-a-constraint.md)). Anything else means the change did more than you meant: fix the definition.
5. **Make sure it still fails when it should,** once, at the end, with every probe in one run: a loosened definition is just as green as a correct one. Put a file no Role covers in the area you changed, and, where the Roles you changed carry constraints, a second file in the right place that breaks one of them (changed only constraints: leave the stray file out). Run the check, see `[UnexpectedFile]` and the constraint's name, and delete the files by their names (no `rm -rf`).
6. **Run `katachi lint`** once. **Deal only with what it says about the Roles and groups you added or changed**: fix it, or tell the user why you kept it. What was there before gets one line at most. It is advice, and names the team uses win over it (`Repository` / `RepositoryImpl` may share a word). Its candidates for `documented = false` are for review: set it on generated output, tool configuration and single files such as a README or LICENSE, and leave the rest.
7. **If the project commits the generated documentation** (a `processors { docs { outputDir = … } }` in the verification module's `build.gradle.kts`), regenerate it with `./gradlew :architecture-test:katachiDocs`, so that it goes into the same commit. CI may run `katachiDocs --arg mode=check`, which fails when the pages are stale.
8. **Leave the change uncommitted unless the user asked for a commit** (`git mv` for a moved file is fine, and so is a plain `mv` where a sandbox refuses `.git/index.lock`: the check sees untracked files too; `git add` it again after you edit its `package` line, or only the bare move is staged), and end with what changed, the result of the check, and what is left for them to decide.

## What not to do

- Do not add a line to the nearest Role's `layout { }` to make an `[UnexpectedFile]` go away. If that Role's `summary` does not describe the file, it needs a Role of its own.
- Do not use `ignore()` or `anyFile()` for files whose contents matter. `ignore()` is for directories katachi should not look inside at all (generated output, a vendored tool).
- Do not write `maxViolations` in the test code; it overrides `-Dkatachi.maxViolations` and cuts the output.
- Do not change the name or package of `val projectArchitecture`.
- Do not rewrite the verification module's `build.gradle.kts`, except for a katachi version bump ([upgrade-katachi.md](upgrade-katachi.md)) or `processors { }` the user agreed to.
- Do not make functions that split the definition `inline`: katachi reads a violation's declaration site off the stack trace, and `inline` shifts it.
