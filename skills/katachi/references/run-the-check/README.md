# Running the check and reading its result

The check is the verification module's Gradle `test` task. Run `./gradlew` yourself: there is no `katachi` command for it. This page says how to run it, keep the log, read the result, and compare two runs (before and after a change to the definition).

Read `:architecture-test` as the Gradle path of the verification module: the Gradle module whose `build.gradle.kts` has `katachi { architecture = "…" }` (`static-analysis/katachi` is `:static-analysis:katachi`). On Windows, run `gradlew.bat` instead of `./gradlew`.

## Run it and keep the log

```sh
mkdir -p build/katachi
./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all > build/katachi/test-<name>.log 2>&1; echo "gradle exit status: $?"
```

- `-Dkatachi.maxViolations=all` puts every violation in the log. katachi prints only the first 10 by default, and a comparison is worthless when the 11th violation onward is missing. Do not write `maxViolations` in the test code: it wins over `-D` and cuts the log again.
- The output goes to the log, not to your screen. Read the log with the commands below instead of pasting all of it.
- `<name>` says what the run is for: `before`, `after`, `report`, or anything else. While the setup's working directory exists you may keep logs in its `tmp/` instead of `build/katachi/` (`build/` is ignored by git in a Gradle project, so the logs never become an `[UnexpectedFile]`).
- Anything else you want Gradle to do goes on the same line: `-Dkatachi.baseline.update=true`, `--project-cache-dir <dir>`. Do not add `|| true`: it hides that the build failed before the check.
- A run takes 10 to 60 seconds once Gradle is warm, the first one a few minutes: give the command a timeout of 10 minutes.
- When the check runs in a `git worktree`, run `./gradlew` from inside that work tree so that it checks the work tree's files.

## Read the result

```sh
grep -E 'Katachi check (failed|found)|BUILD (SUCCESSFUL|FAILED)|There were failing tests|Showing first' build/katachi/test-<name>.log
```

| What the log has | What it means |
|---|---|
| `BUILD SUCCESSFUL` | The check passed. A `Katachi check found N warnings` line, if there is one, lists warnings (`[AmbiguousLayout]` and the like) that never fail the check |
| `Katachi check failed: N violations (...)` | The check failed. The violations follow, one `[Kind] file:///<absolute path>` heading each. **N is the number to report.** Its breakdown uses shorter names than the headings: `Unexpected` is `[UnexpectedFile]` and `[UnexpectedDirectory]`, `FileConstraint` is `[UnsatisfiedFileConstraint]` |
| `There were failing tests` and no `Katachi check failed` | Another test of the module failed, or the definition threw while it was built (a constraint line katachi does not accept, say): read the message under the failed test's name |
| `Could not connect to the Gradle daemon`, or a log of a few lines with no result at all | Gradle did not start. In a sandbox without access to localhost it fails the same way every time: run the command with the permission that lifts the sandbox (`katachi lint` too, because it runs Gradle). Otherwise run it once more as it is; do not add options |
| Neither of them (`BUILD FAILED` with a compile error, for example) | The build did not get as far as the check. Read the end of the log and fix that first: **this says nothing about the definition, so never report it as 0 violations** |
| `Showing first N (M more...)` | The log is cut off, so it cannot be compared. Run it again with `-Dkatachi.maxViolations=all`; if it is still cut off, the test code passes `maxViolations` to `assert()`, so remove that |

List the violations (the headings, without `[MissingDescription]`, which goes down as descriptions are written):

```sh
list() { grep -E '^[[:space:]]*\[[A-Za-z]+\] ' "$1" | grep -vE '^[[:space:]]*\[(Incubating|MissingDescription)\]' | sed "s/^[[:space:]]*//; s|file://$PWD/||" | sort; }
list build/katachi/test-<name>.log
```

An `[UnexpectedDirectory]` counts once however many files are in it, and nothing below it was checked, so more violations can appear once it is declared (`git ls-files <dir> | wc -l` says how many files it hides).

**To say why a file fails, read its paragraph** (the headings have only the path). One example per kind and directory is enough. For an `[UnexpectedFile]`, `Nearby locations` in it shows which names the Roles of that directory accept.

```sh
for f in ProfileViewModel.kt OrderRepository.kt; do grep -A14 "^ *\[.*/$f" build/katachi/test-<name>.log | sed '/How to fix:/q'; done
```

The number of `[MissingDescription]` warnings: `grep -c '\[MissingDescription\]' build/katachi/test-<name>.log`.

## When the log is long

Never `cat` or read the whole log: a violation takes about 18 lines, most of them the same for every file of a directory. Above about 30 violations, count them per kind and directory before you list any:

```sh
list build/katachi/test-<name>.log | sed -E 's|/[^/]*$||' | sort | uniq -c | sort -rn    # list() as above
```

If that table is still long, give the log to a subagent (the brief: "The brief" in [dividing-the-work.md](../setup/dividing-the-work.md)) and ask for a table of **kind × directory** with the count and 3 sample paths per row, plus any violation whose message differs from the rest of its kind. Decide from the table, and read the full text of a violation only for the samples you act on.

## Report the result without fixing anything

When the user only wants to know what fails, change nothing in the project (the log in the ignored `build/` is fine), and answer with:

1. the total, and one line per group of violations with the same cause: how many, where, what is wrong
2. for each group, which side looks out of date and why. The project's own rules (`AGENTS.md`, `CONTRIBUTING`) and `git log --stat -- <path>` usually settle it: a file that breaks a written rule is a mistake in the code; a new kind of file that came in on purpose is a gap in the definition
3. what you would do about each, as a proposal

There is no need to open [fix-violations](../fix-violations/README.md) for that.

## Compare two runs

Run the check before the change and keep the log as `test-before.log`, make the change, run it again as `test-after.log`, then compare their violations (with `list()` from "Read the result", in the same call; the setup and the other references use these names too):

```sh
list build/katachi/test-before.log > build/katachi/violations-before.txt
list build/katachi/test-after.log > build/katachi/violations-after.txt
diff build/katachi/violations-before.txt build/katachi/violations-after.txt && echo "no difference" || true    # diff exits 1 when they differ
```

- No difference: the check result is the same. A `<` line exists only before, a `>` line only after.
- Check first that both logs reached the check and neither is cut off (see the table above). A log without a result compares as "everything went away", and a cut-off one as a false difference.
- **If the earlier log was green (no violations), this is nothing against nothing, and it cannot tell you that the change loosened the definition.** Put a file that no Role covers somewhere, run the check, see `[UnexpectedFile]`, and delete the file.
- A refactoring of the definition (setup 3-3) should change nothing: any difference means the definition changed what it accepts, so fix the definition instead of taking the earlier log again. When the result is meant to change (add-and-update), each `<` line should be a violation you meant to remove and there should be no `>` line.
