# Upgrade katachi

katachi is still on 0.x, so a minor version can change the DSL. Upgrade on its own, not mixed into other changes, so a failure points at the upgrade.

## 1. Read what changed

Read the release notes of every version after the current one, up to the target, as text (the page is https://github.com/TBSten/katachi/releases):

```sh
curl -fsSL https://api.github.com/repos/TBSten/katachi/releases/tags/v<version> | jq -r .body    # or: gh api repos/TBSten/katachi/releases/tags/v<version> --jq .body
```

`…/releases?per_page=30` with `jq -r '.[].tag_name'` lists the versions in between. Without a target from the user, take the latest release (`…/releases/latest`). Note the breaking changes (they say what to write instead), the experimental APIs the definition uses, and the requirements.

One version's notes are a few KB: read them yourself. For three or more versions, ask a subagent (the brief: "The brief" in [dividing-the-work.md](../setup/dividing-the-work.md)): give it the versions and the verification module's directory, and ask for the breaking changes and deprecations that touch an API the definition calls, each with the version, the old name and what to write instead, at most 30 lines.

The current version is in the verification module's dependencies: `me.tbsten.katachi:katachi:<version>` and the `me.tbsten.katachi` plugin in `architecture-test/build.gradle.kts`, or the `katachi` entry in `[versions]` of `gradle/libs.versions.toml` when they are written through the catalog.

## 2. Take the result before the upgrade

```sh
mkdir -p build/katachi
./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all > build/katachi/test-before.log 2>&1; echo "gradle exit status: $?"
```

This is step 2 of "The loop every change follows" in [README.md](README.md): every violation goes into the log, so step 4 can tell what the upgrade changed.

## 3. Bump every katachi artifact together

The plugin (`me.tbsten.katachi`), `katachi`, and `katachi-konsist` / `katachi-konture` / `katachi-json` / `katachi-yaml` / `katachi-xml` / `katachi-markdown` if they are there, all to the same version. With the catalog that is usually one line in `[versions]`; written as literals, it is each line in the verification module's `build.gradle.kts`. In the build files, change only the version. The definition files are yours to change: **make the edits the breaking changes ask for now, before the first run,** rather than collecting compile errors.

| Coming from | What the definition needs |
|---|---|
| before 0.5.0 | `title`, `summary`, `description` and `documented` became extension properties. Every file that writes `summary = …` inside a group or a Role needs `import me.tbsten.katachi.dsl.summary` (likewise `title`, `description`, `documented`), or it fails with `Unresolved reference 'summary'`. The ones directly inside `architecture { }` need none. Find the places with `grep -rnE '(^|[^A-Za-z.])(title|summary|description|documented) *=' <verification module>/src/test/kotlin`. A file that has `import me.tbsten.katachi.dsl.*` needs nothing. With more than a few files, add the lines with one script, not file by file |

Check the new version's requirements in its release notes (the Kotlin version katachi needs, JDK 17 or later). If the project's Kotlin is too old, stop and ask the user: upgrading Kotlin changes the existing build.

## 4. Run the check, compare, and fix what the upgrade broke

```sh
./gradlew :architecture-test:test --console=plain -Dkatachi.maxViolations=all > build/katachi/test-after.log 2>&1; echo "gradle exit status: $?"
```

Then list the violations of both logs and compare them:

```sh
for n in before after; do grep -E '^ *\[[A-Za-z]+\] ' build/katachi/test-$n.log | grep -vE '\[(Incubating|MissingDescription)\]' | sed "s/^ *//; s|file://$PWD/||" | sort > build/katachi/violations-$n.txt; done; diff build/katachi/violations-before.txt build/katachi/violations-after.txt && echo "no difference"
```

Read the difference as step 4 of the loop in [README.md](README.md) says: the `<` lines (only before) and `>` lines (only after) are what the upgrade changed. When the check was green before, the comparison proves nothing by itself, so prove in one more run that the check still fails: a stray file no Role covers (`[UnexpectedFile]`) and a file that breaks one content constraint (`[UnsatisfiedFileConstraint]`), both deleted afterwards (step 5 of the loop). Leave out step 6: what `katachi lint` says about the definition is not part of an upgrade.

- **A compile error in the definition**: an API changed. Find the replacement in the release notes or the API reference (`grep` the name in https://tbsten.github.io/katachi/api-docs/katachi/llms.txt, or `katachi-konsist/llms.txt` there); do not guess from a similar name. The comparison cannot run until the definition compiles.
- **`>` lines with no change to the project**: a newer katachi checks something it did not before, or reads a layout differently. Read what the release notes say about it. Fix the definition when the project is right; when the project is wrong, list it for the user ([../fix-violations/README.md](../fix-violations/README.md)).
- **`<` lines**: a violation that went away with no change to the project is a change too (a check that no longer fires). Find it in the release notes before you accept it.
- **Warnings that are new** (`[AmbiguousLayout]` and the like) do not fail the check, but say what they found; fix them or tell the user.

If the project commits the generated documentation, regenerate it (`./gradlew :architecture-test:katachiDocs`): the output can change between versions.

## 5. Keep the tools in step

The `katachi` command and this skill follow the same version numbers. Look at `katachi --version` first: when it already is the new version, there is nothing to say. Otherwise tell the user how to update them, rather than doing it yourself:

- `brew upgrade katachi` (on Windows: `scoop update katachi`; without Homebrew or Scoop: change the version in `@file:DependsOn` of the `katachi.main.kts` the setup wrote. If the working directory has been deleted since, write that file again as [without-the-katachi-command.md](../setup/without-the-katachi-command.md) says, with the new version)
- `gh skill update katachi` (or `npx skills update`, for a skill installed with `npx skills`)

New features of the version (a new helper that could replace hand-written Roles, say) are not part of the upgrade. Name at most one or two that fit the project, as something for later.
