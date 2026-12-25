# Two pull requests: fix the existing code, then add katachi

Installing katachi, or changing the definition, often changes existing code too: a file moved to where its Role says, a class renamed, an import removed to satisfy a constraint. **Do not put that and the katachi setup in one pull request.** Make two.

| | PR 1: fix the existing code | PR 2: add katachi |
|---|---|---|
| What it holds | Only changes to files that already exist: moves, renames, deletions, an import or a declaration rewritten to satisfy a rule | The verification module (`architecture-test/`), `ProjectArchitecture.kt` and the split definition, the `include(...)`, the version-catalog aliases, the CI job, the generated documentation, `.gitignore` |
| Why it is its own PR | The reviewer reads a refactor, and the project's own tests answer whether it is safe. It makes sense without katachi, so it can be merged, or reverted, alone | The reviewer reads the definition and answers one question: does it describe the project as it is? |
| What proves it | The project's own tests (`./gradlew check` or the task the project already uses). katachi is not there yet | `./gradlew :architecture-test:test` is green on the project after PR 1 |
| Merge order | First | After PR 1. Branch it from the merged default branch (or stack it on PR 1's branch if the user wants to open both at once) |

## When there is no PR 1

If nothing in the existing code had to change (the definition describes the project as it is), there is nothing to split: open the katachi PR only. Do not make an empty or cosmetic PR 1.

## How to split

1. **Keep the code fixes apart as you work.** Commit each kind of fix (moves, renames, a rewritten import) on its own, before the commit that adds or changes the definition. This is what makes the split a matter of branch names, not of untangling one diff. Where the fix is not yet agreed with the user, it is not yet a commit (Common rules in [../SKILL.md](../../SKILL.md)).
2. **Put every code fix on PR 1's branch, and every katachi file on PR 2's.** A fix that exists only because of a rule you wrote (a file moved so that a new Role matches it) still belongs to PR 1: the rule is in PR 2, the move is not.
3. **PR 1 must be green without katachi.** Run the project's own tests on its branch. When katachi is already in the project, its check runs there too: PR 1 must add no violation, and may keep the ones PR 2 removes (say so in its description; if CI has to be green on every PR, merge the definition first when it does not depend on the fixes). Moves and renames are where a test that reads a resource by a relative path breaks (setup 4-2).
4. **PR 2 must be green with katachi.** On a branch that has PR 1's changes, run `./gradlew :architecture-test:test` ([run-the-check](../run-the-check/README.md)). If it shows an `[UnexpectedFile]` that a PR 1 fix would have removed, the fix is in the wrong PR or is missing.
5. **Say in each description what the other one is.** PR 1: "the definition that these changes satisfy is in <PR 2>". PR 2: "needs <PR 1> merged first".

## What this does not change

- Open a PR only when the user asked for it. The setup's task ends at the report (setup 6).
- Fixes to existing code still need the user's consent first (Common rules in [../SKILL.md](../../SKILL.md)). This page is about where the fixes go once they are agreed.
- Follow the project's own PR conventions (title format, template, labels) in both.
