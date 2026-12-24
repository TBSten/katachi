# Follow files that moved

A package was renamed, a module was split or merged, a directory was reorganized. The check now reports the new place, often as **one `[UnexpectedDirectory]` for a whole moved module** (nothing below it was checked, so its files and their constraints are not listed), and `[MissingFile]` where a Role declared a single file that is gone. It does not report the old place: a Role whose pattern matches nothing any more is silent, so you have to look for it yourself.

## First, make sure the move is the intended structure

The check failing after a refactor is katachi doing its job: it noticed that the structure changed. Before you follow the move, confirm that the new place is what the team wants (the user asked for the refactor, or the PR says so). If files moved somewhere that contradicts the architecture, the move is what should be fixed; say so to the user instead of changing the definition.

## Map the move

`git show --stat -M <commit>` (`git diff --stat -M <base>..HEAD` for several commits, `git status` for an uncommitted refactor) prints one line per moved file. Up to a few dozen lines, read it yourself. A refactor of hundreds of files does not belong in the main context: ask a subagent (the brief: "The brief" in [dividing-the-work.md](../setup/dividing-the-work.md)) for the mapping only: which old directories or patterns became which new ones, how many files each pair holds, and the exceptions (files that moved somewhere else, or that were deleted). You rewrite the layout from that table.

Then find every line of the definition that names the old place. A path is spelled three ways there, and constraints and `example()` carry it too:

```sh
grep -rnE 'core/data|core\.data|"core" / "data"' <verification module>/src/test/kotlin    # directory, package, layout segments
```

## Change the layout, not the meaning

- **Rewrite the paths in the Roles that describe the moved files,** in `layout { }` and in the lines grep found: a `` `package`("…") `` or `` `import`("…") `` line of a `ktFileContent { }` names the old package when the package moved too (other Roles import it as well). Keep the Roles' names, `summary` and rules; only where the files live changed. If the definition pulls a shared directory out into a `val` or a function, change it there once.
- **A module that left its parent directory** (`core/data` → `data`) leaves the group that stands for that directory. When the groups mirror the directories, give it a group of its own (`Data`, in `data/DataGroup.kt`) and move its Role files there: directory, `package` line, the import and the call in `ProjectArchitecture.kt`, and the calls in the group they left. `katachi lint` may then list that group for the word its Roles share; keeping the names is right. When they do not, keep the group. Say which you did.
- **A module split in two** usually means one group becomes two groups (or a group with two sub-groups), each holding the Roles of its own files. Do not leave one Role whose layout now lists both modules if the two hold different kinds of files.
- **Modules merged into one**: the Roles stay one kind of file each. Merging their layouts is right only when the files really are the same kind.
- **A wildcard that now matches more than before** (for example `"feature" / "*" / …` after new feature modules appeared) is fine when every match is the same kind of file. Check that the Role's `summary` and constraints still hold for all of them.
- **Package directory and module directory with different names** (module `appConfig`, package `appconfig`): when a layout names the same `*` twice with `capture("feature")`, katachi requires the two places to have the same value and reports `[CaptureMismatch]` otherwise. When the package spells the module's name in another case (`appconfig` for `appConfig`, `userprofile` for `user-profile`), write that conversion at the package level (`capture("feature").flatCase`, `.camelCase`), as the block suggests. Give each its own name if they can differ in other ways.
- **Renamed group or Role**: if the definition is split one Role per file, rename the file and the function too, so the files keep lining up with the architecture.

## Then

Run the loop in [README.md](README.md): compare before and after. The violations that went away should all lie in the new place; anything else that changed means the layout now says something different from before. In one more run, confirm that three things still fail: a stray file in the new place, a file at the old place (usually one `[UnexpectedDirectory]`), and, where the Roles carry constraints, a file in the new place that breaks one. Delete them afterwards file by file: their directory holds the sources that moved there. If a document such as the README still names the old place, tell the user; it is theirs to change.

If the project commits the generated documentation, regenerate it: the pages carry the paths.
