# Failing only on new violations (the baseline)

Many violations are real but the team will fix them later, and the check should fail only on new ones: that is the baseline. **A request for just that ("fail only on new violations") is the go-ahead**; otherwise propose it and ask first, because it is experimental. Read https://tbsten.github.io/katachi/guides/baseline.md . In short:

- `baseline()` directly in `architecture { }`. It is a member of that block, so it needs no import of its own (`import me.tbsten.katachi.dsl.baseline` does not compile), only the opt-in to `ExperimentalKatachiApi` if the file does not have it yet. The baseline file is `katachi-baseline.json` at the project root by default
- The baseline file is checked too, so declare it in a Role (`"BaselineFile".role { layout { "katachi-baseline.json".file() } }`)
- `./gradlew :architecture-test:test -Dkatachi.baseline.update=true` writes the current violations into it; `-Dkatachi.baseline.prune=true` removes entries that were fixed (`[StaleBaselineEntry]`). Both are refused on CI (`CI=true`). The update run prints `29 violations recorded`, and every later run `held back 29 violations`: `grep` for these
- Before the update, fix what the definition got wrong and what is cheap: a kind of file the project's documents describe but no Role declares would otherwise come back as a "new violation" with the next such file. If that is more than you were asked for, record it and say so
- **A recorded `[UnexpectedDirectory]` hides every new file below it,** because nothing there is checked. Name these directories to the user; a Role for them is what makes the promise "fails on new ones" true there
- Then put one stray file in a directory that is checked, see the check fail with exactly that one, and delete it

A baseline hides violations; it does not fix them. Tell the user how many went into it and of which kinds, that `katachi-baseline.json` has to be committed (CI fails as before without it), and that fixing one later means pruning its entry.
