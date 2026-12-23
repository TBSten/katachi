### 3-3. Refactor the definition

Go over the 3-2 definition with the checklist below, and tidy it up **without changing the check result.** When you wrote it split from the start, most items are already true. When unsure about an API, read the llms.txt in "When unsure about an API" in 3-1.

**Refactoring checklist** — go from the top; skip anything that does not apply.

- [ ] **Files and packages are split.** If `oneRolePerFile` from 1-3 is `yes`: one Role per file (`<group>/<Role>Role.kt`), one group per file (`<group>/<Group>Group.kt`), and `ProjectArchitecture.kt` only calls the groups. The naming is in "Where the definition files go" in 3-2. If it is `no`, skip this item
- [ ] **No group or directory name matches `.gitignore`.** Do not name a group `Build` or `Out`: its directory becomes `build/` or `out/` (use e.g. `BuildLogic`). After splitting, run `git ls-files --others --ignored --exclude-standard <verification module>/src` and confirm it prints nothing (no definition file is ignored). An ignored file never shows up in `gitTracked()`, so a gap in the definition goes unnoticed
- [ ] **Role and group names are UpperCamelCase.** `"Feature".group { }`, not `"feature".group { }` ("One Role = one kind of file" in 3-2). `katachi lint` lists the names that start lowercase
- [ ] **The functions used for splitting are not `inline`.** katachi reads a violation's declaration site off the stack trace, and `inline` shifts the line numbers
- [ ] **The split definition files cause no violations.** The definition files are checked too. The `layout { }` of the Role that covers the verification module accepts files as deep as the deepest definition file (e.g. `<group>/<sub>/<Role>Role.kt`: the depth of the nested groups + 1)
- [ ] **One Role = one kind of file.** Every Role has been gone over with the three questions of "One Role = one kind of file" in 3-2. `katachi lint` prints no `Roles that seem to hold files of different kinds` line (ja: 「種類の違うファイルを1つの Role に抱えていそうなもの」), or the reason for keeping each Role it lists is in the warning on step 3 (0-3, "Progress")
- [ ] **Gradle is the one line `gradle()`.** No Gradle files are declared in hand-written Roles (except `buildSrc` and builds added with `includeBuild`). Constraints on build files (the ones marked `constraintOnly` in the report) are written in 3-4
- [ ] **No catch-all Roles are left.** Roles that gather `anyFile()` / `ignore()`, or whose `layout` means "anything, as long as it is here", have a file name pattern, or are noted in the report as needing a constraint in 3-4 ("Do not stop at placement" in 3-2; 3-4 closes this item once the constraint is written)
- [ ] **The descriptions are complete.** `title` / `summary` / `description` on Roles and groups, and, where it helps a reader, `example()` (the name of a real file) on Roles. Take the content from `roles` in the step 1 report. The Roles you decided to give `documented = false` by the 1-2 guidelines say so. A group whose Roles are all `documented = false` says so too; otherwise the generated documentation gets a page for it with only its heading and summary
- [ ] **Duplication is shared.** The same `layout` is not copied into several Roles (pull it out into a function). A value that keeps coming up, like a package directory, is pulled out into a `val`. The place both have is the `<Group>Group.kt` of the group that shares it: a plain `val` there, or a Role of its own for a shared function (the table in 3-2). Three or four short repetitions are fine as they are
- [ ] **The check result is the same before and after** (not in a project done in one pass). "Compare before and after" below ends with "has not changed"

#### Compare before and after

Not in a project done in one pass: go on to `katachi lint`.

**If going over the list changed nothing in the definition,** copy the log (`cp build/katachi/test-before.log build/katachi/test-after.log`; 3-4 starts from it). Otherwise run the check the same way as in 3-2 into `build/katachi/test-after.log`, and compare the two as "Compare two runs" in [run-the-check](../../run-the-check/README.md) says (`[Kind] path` for each violation, not the line numbers). **If there is a difference, fix the definition rather than taking the earlier log again.** A log that shows only the first violations (`Showing first ...`) cannot be compared: take it again with `-Dkatachi.maxViolations=all`.

A missing `summary` or `description` is not reported, so check that item by reading. **And a green log cannot tell you that the definition is too loose**: put a file that no Role covers somewhere, see `[UnexpectedFile]`, and delete it (one run with the probes of 3-4 does for both).

#### katachi lint

Record the files you created or changed in `changedFiles` (the split files can be one entry by directory), and run `katachi lint` again. It runs Gradle, prints a count per inspection and exits 0 whatever it finds, so read its lines. (It exits 1 when the definition does not compile, or when `katachiDefinition.entry / group / role / architectureTest` are all borrowed one by one: merge them into one `katachiDefinition(...)`.)

| `lint` prints | Do |
|---|---|
| `Files not split` 「分けていないファイル」 (with `oneRolePerFile: yes`), `Flat groups` 「平たい group」 | Always fix: they are mechanical. `Files not split` also names two groups or two Roles of the same name in different packages, although each has its file: give each its own name (`CoreTest`, `ServerTest`) |
| `Roles that seem to hold files of different kinds` 「種類の違うファイルを1つの Role に抱えていそうなもの」, `Gradle files are declared in hand-written Roles` 「Gradle のファイルを手書きの Role で宣言…」, `Role and group names starting with a lowercase letter` 「小文字で始まる Role・group の名前」 | Fix, or write why you keep it in the warning on step 3; "not done" is not a reason |
| `Groups with 3 or more Roles that start or end with the same word` 「同じ語で始まる・終わる Role が 3 個以上並ぶ group」 | The same. **The team's vocabulary wins**: when the word is part of the names the project uses (`Repository`, `RepositoryImpl`), keep them and write that as the reason |
| `Candidates for documented = false` 「documented = false の候補」 | Review, not a count to bring to 0: set `documented = false` (`import me.tbsten.katachi.dsl.documented`) on the ones the 1-2 guidelines name |
| Only `Role check: no role seems to hold files of different kinds` 「種類の違うファイルを抱えていそうな Role は見つかりませんでした」 | Nothing was found |

Once each line is dealt with, mark `3-3` done. The constraints on contents come next, in 3-4: they change the check result, which this section must not. **Go on to 3-4 (its part 3, in a project done in one pass)**: it goes through every rule of the report, and a definition without them only checks where files are. A constraint that is already inline when you get here (a definition that existed before, or one the user wrote) is pulled out the same way in 3-4, which is also where this refactoring leaves it.
