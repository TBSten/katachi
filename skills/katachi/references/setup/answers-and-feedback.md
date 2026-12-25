# Answers and feedback the user hands back from the page

Read this when the user pasted something copied from `check-list.html`, or saved it as a file. The fields and the script are in [0-3](step0/0-3-checklist-and-report.md).

## Answers

The user can answer in the browser, in "Questions for you" of the checklist and "4. Questions for you" of the report. Once there is an answer or a feedback comment, a small menu appears at the bottom right of the page, and the user hands things back in one of two ways. Either way, copy the entries into `answers` of the block they belong to:

- **"Copy all"** copies text to paste into the chat: one line saying what the answers are for, a line listing the ids still open (if any), and a ```` ```json ```` block with `{"checklist": {"answers": {"q1": {…}}}, "report": {"answers": {"cq1": {"answer": "…", "note": "…"}}}}`. If there is feedback (below), it follows in the same paste. Only what was not copied before goes in; when everything was, all of it is copied again.
- **"Save as JSON"** saves the same JSON as a file (`katachi-answers.json`).

The outermost keys are the ids of the blocks (`checklist` / `report`); a block with no answers is left out. An entry whose `note` is `null` was a plain pick.

**Then act on them.** The JSON has the shape `merge` takes, so one call writes the answers in:

```sh
python3 <skill>/scripts/checklist.py <workdir>/check-list.html merge <<'JSON'
{"report": {"answers": {"cq1": {"answer": "…", "note": null}}}}
JSON
```

An answer that changes the definition is a change like any other: make it with the loop of [../add-and-update/README.md](../add-and-update/README.md) (the result before, the change, the comparison, one probe), and no other page of the setup. An answer that keeps things as they are changes nothing. End with what you did for each id.

## Feedback

The page also has a **Feedback mode** (the button at the bottom right). The user clicks any item on the page (Shift-click adds more items to the same comment), writes a comment, and copies all comments at once with "Copy all" in the same menu (together with any answers). What you receive looks like this:

```text
Feedback on the katachi installation checklist (check-list.html), 2 item(s). "Target" is the place in that file's JSON; its head, checklist. or report., names the JSON block (id). …

1. Codebase report › 2. Elements (candidate roles) › App › Ui › ViewModel
   Target: report.roles[name=ViewModel]
   > feature modules have ViewModels too (feature/*/src/...)

2. Codebase report › 1. Architecture findings › Main frameworks and 1 more
   Target: report.overview.frameworks (Codebase report › 1. Architecture findings › Main frameworks)
   Target: report.overview.targets (Codebase report › 1. Architecture findings › Targets)
   > add the versions
```

An entry with several `Target` lines is one comment the user put on several places at once (Shift-click); the name in parentheses is what that place is called on the page. Apply the comment to every one of them.

Under each `Target` there may be one more line. `Quote: "…"` is the part of the text the user selected before writing, so the comment is about those words. `Shows: "…"` is what that place said when the comment was saved (cut to about 120 characters); if your JSON no longer says that, you may have changed it since.

`Target` starts with the block (`checklist.` or `report.`) and points into its JSON: `report.roles[name=ViewModel]` is the `roles` entry of the report whose `name` is `ViewModel`, `report.roles[name=ViewModel].forbidden[0]` the first entry of its `forbidden`, `report.excluded[path=third-party/].reason` one field of a row, `report.roles[group=App.Ui]` the roles in that group, `checklist.steps[id=3].items[id=3-2]` an item of the checklist, `report.overview.language` a key, `report.directoryTree: app/src/` a line of the directory tree, `report` the whole report, and `page` the whole page. For each comment, fix that entry (check the code again if the comment says the facts are wrong), or tell the user why you did not. Then tell the user which ones you changed. The comments stay in their browser until they delete them.
