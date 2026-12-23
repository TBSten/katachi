### 0-3. Reading and writing the checklist and report

`check-list.html` is **a single HTML file that carries its data as JSON inside it.** One page shows the checklist and, below it, the codebase report. The HTML is only a rendering shell: **the only thing you read or write is the JSON**, in two blocks:

```html
<script type="application/json" id="checklist">     the checklist (progress, preferences, violations, questions q…)
{
  ...
}
</script>
...
<script type="application/json" id="report">        the codebase report (step 1; questions cq…)
{
  ...
}
</script>
```

"The checklist" and "the report" in these steps mean these two blocks, not two files.

#### How to read and write the JSON

**Use the script that comes with this skill** (Python 3, nothing to install). It touches only the two blocks, keeps them valid JSON, and refuses a key or a type the page does not know, so you need not write an editing script of your own:

```sh
checklist() { python3 <skill>/scripts/checklist.py <workdir>/check-list.html "$@"; }
checklist show                                   # what is filled in, in a few lines
checklist show 'report.roles[name=ViewModel]'    # one value (or a whole block: show report)
checklist example report                         # a filled-in example: every key and its type. Read it once before step 1
checklist merge <<'JSON'                         # add or change: write several sections in one call
{ "checklist": { "meta": { "version": "0.5.0", "git": "yes" } },
  "report": { "overview": { "language": "Kotlin" }, "roles": [ { "importance": 5, "name": "ViewModel", "…": "…" } ] } }
JSON
checklist done 0-1 0-2                           # mark items done (undone 0-2 takes it back); it says what those items left empty
checklist warn 4 "2 violations are left"         # a warning on step 4; without the text, clear it
echo '[]' | checklist set checklist.violations   # replace a whole value (to remove an entry, say); like merge, it reads stdin
checklist left                                   # what is not filled in or not done yet (step 5)
```

`merge` goes key by key: a list of objects gains the new entries, and an entry with the same `id`, `name` and `group`, or `path` is updated in place (after renaming a Role or moving it to another group, `set` the whole list, or the old entry stays), so sending a Role again with only `name`, `group` and `forbidden` changes only its `forbidden`. A list of plain strings is replaced as a whole. A shell function does not persist across calls: repeat the `checklist()` line at the top of each. **A write that worked prints `written`.** Anything else means that nothing was written: repair the JSON and send it again before you go on, and do not put the next step (`scaffold`, say) into the same command. When the JSON is long, write it to a file in `<workdir>/tmp/` and pass it with `< file`.

**Without Python 3**, edit the lines between the opening tag of the block and the next `</script>` with your file editing tool:

- Read them with `sed -n '/^<script type="application\/json" id="report">/,/^<\/script>/p' <workdir>/check-list.html`, never the whole file (about 200 KB, mostly the page's script and style).
- Make the text you replace match one place only: start it at the `"id"` line of the item or step you change. Each block is followed by an example in an HTML comment with the same ids; never edit it.
- Keep it valid JSON (double quotes, no trailing commas, `null`), and both tags alone on their own lines. Read the block back after every write.

Either way: never touch the HTML outside the two blocks, and never replace the file with a fresh copy once it has data in it.

`null` and an empty array mean "not filled in yet". The exceptions are the arrays that can rightly stay empty once you have looked: the report's `excluded` (nothing tracked needs leaving out), `questions` (nothing to ask) and `templates` and `templateSets` (no Role suits a template, or no files are created together, 6), and the checklist's `violations` and `questions`. When you looked and found nothing, leave them `[]`; the page shows them as "None" (ja: 「なし」).

#### Arrays: add entries, never drop them

Add an entry by appending an object to the array; keep the entries already there. The one exception is `violations`: when 6-0 fixes a violation recorded there (the log of the check no longer shows it), remove its entry, and once the array is empty, clear the warning on step 4. Otherwise the fixed violation stays on the page and in the report from step 6. One entry per thing (one file, one Role, one question). Do not add a second entry for something already recorded (the same `path` or `name`). The fields each array takes:

| Array | Where | Fields |
|---|---|---|
| `changedFiles` | checklist | `path` (relative to the project root), `change` (`New` / `Modified`; on a Japanese page, `新規` / `変更`), `summary` |
| `violations` | checklist | `violation`, `location`, `whyNotFixed`, `suggestion` |
| `questions` | checklist | `id` (`q1`, `q2`, …), `question`, `observed`, `options` (array), `recommendation` |
| `questions` | report | `id` (`cq1`, `cq2`, …), `question`, `observed`, `options` (array), `recommendation` |
| `modules` | report | `path`, `kind`, `responsibility`, `buildFile`, `deviation` (only when it differs from the other modules of its kind) |
| `roles` | report | `importance`, `name`, `group`, `layout`, `naming`, `allowed` / `forbidden` / `examples` (arrays), `count`, `note`; `constraintOnly: true` for a constraint on a Gradle build file (1-2). An entry of `allowed` / `forbidden` is `{ "text", "by", "how" }`, or a plain string while nobody has decided how the rule is checked (1-2 says when; 3-4 turns the strings into objects): `by` is `ktFileContent`, `fileConstraint` or `none`, `how` is the pattern the constraint holds files to (for `none`, the reason) |
| `excluded` | report | `path`, `reason` |
| `templates` | report | `role`, `files` / `params` (arrays), `basedOn`, `reason` |
| `templateSets` | report | `name`, `members` / `params` (arrays), `reason` |

In `questions`, `options` are shown lettered A, B, C, … in their order. **Start `recommendation` with the letter of the option you recommend**, then the reason (`"B. The modules already follow it"`). The page marks that option as recommended and offers "Use the recommendation" only when the text starts with the letter. Without it the user sees only the text.

Number question ids on from the last one in the same block: the report's are `cq…` and the checklist's `q…`, so they never collide.

Two rules the arrays keep:

- **No Gradle build file as a Role.** `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties` and the version catalog are covered by `gradle()`, so they are not Role candidates (except `buildSrc` and builds added with `includeBuild`). For a constraint on a build file, add a `roles` entry with `constraintOnly: true` and the reason in `note`.
- **Nothing in `excluded` that `.gitignore` already leaves out.** katachi never looks at ignored files in the first place (`git check-ignore -q <path>` tells you).

`changedFiles` takes one entry per file, but when the definition grows to dozens of files, record them as **a single entry with a directory or a wildcard** (`"path": "architecture-test/src/test/kotlin/**", "change": "New", "summary": "the whole architecture { } definition (12 files)"`). A file changed again later needs no second entry.

#### Answers

Answers to `questions` go into `answers` of the same block, keyed by the question's id (`q…` is the checklist, `cq…` the report):

```json
"answers": {
  "cq1": { "answer": "Subpackages are allowed", "note": null, "answeredAt": "2026-11-10T09:30:00+09:00" }
}
```

**When the user hands something back from the page** ("Copy all" / "Save as JSON" text with answers, or a list that starts with "Feedback on the katachi installation checklist"), read [../answers-and-feedback.md](../answers-and-feedback.md) then; you do not need it before.

The page is in the user's language, so tell the user the names they see. On a Japanese page: "Questions for you" is 「ユーザに確認したいこと」, "Copy all" is 「まとめてコピー」, and "Save as JSON" is 「JSON を保存」.

#### Write down what you learn as you go

**Do not save everything up for the end.** If you get interrupted partway through, the entire investigation is lost. Write each section of the report as soon as it is filled in: for step 1 that means `overview`, `architecture`, `modules` and `directoryTree` once you know the structure, then `roles` and `excluded` (per group of modules in a big project). **Only the main agent writes**; subagents return their results, and the main agent writes them in order.

#### Progress

The checklist's JSON has `steps`. Progress is the `done` of each item:

```json
{
  "steps": [
    {
      "id": "4",
      "title": "Verify",
      "warning": null,
      "items": [
        { "id": "4-1", "label": "...", "done": false }
      ]
    }
  ]
}
```

The item ids are `0-1` `0-2` / `1-1` `1-2` `1-3` / `2-1` `2-2` / `3-1` `3-2` `3-3` `3-4` / `4-1` `4-2` `4-3` / `5-1` `5-2`, plus **`6-1` `6-2` `6-3` `6-4` for the optional step 6** (the step has `"optional": true`). Mark 6-1 to 6-4 only if you did 6-A to 6-D.

- **"Mark `<id>` done"** in these steps means: set that item's `done` to `true` (`done <id>` of the script). Do not rewrite `label`.
- **"Put a warning on step `<n>`"** means: set that step's `warning` to one line of text (`null` clears it). A step with a warning turns yellow on the page, and stays open even once it is complete.

After marking a section's items done, read the next row of the table in `references/setup/README.md`, including the chapter introductions (`step3/README.md` and so on), which have no items.

`meta` (0-2), `preferences` (1-3) and `answers` sit next to `steps`; `violations`, `questions` and `changedFiles` are the arrays above.
