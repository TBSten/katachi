#!/usr/bin/env python3
"""Read and write the two JSON blocks (checklist, report) of the setup's check-list.html.

  checklist.py start en|ja [DIR]       begin a setup, in the Gradle root: make the working directory, fill in what a
                                       command can tell, and print the project's files (DIR: the module, architecture-test).
                                       Where katachi is set up it makes nothing and says so (--again: all the same)
  checklist.py FILE show [PATH]        print a block or one value of it (no PATH: what is filled in, in short)
  checklist.py FILE example [PATH]     print a filled-in example of a block (to see the keys and their types)
  checklist.py FILE merge < JSON       add to it: {"checklist": {...}, "report": {...}} on stdin
  checklist.py FILE set PATH < JSON    replace one value with the JSON on stdin (to remove an entry, say)
  checklist.py FILE roles [NAME=N...]  fill report.roles from the definition, after `katachi lint`: name, group, layout,
                                       naming and count of every Role. NAME=N: the importance of a Role (1 to 5, else 3)
  checklist.py FILE imports            give every file of the definition the header and the imports it lacks, before a run
  checklist.py FILE done ID...         mark items done (0-1 0-2 ...; all: every item of steps 0 to 5)
  checklist.py FILE undone ID...       take the mark back
  checklist.py FILE warn STEP [TEXT]   put a warning on a step; without TEXT, clear it
  checklist.py FILE left               list what is not filled in or not done yet (the review of step 5)

PATH starts with the block: checklist.meta, report.roles, report.roles[name=ViewModel].forbidden

merge: objects are merged key by key. A list of objects gains the new entries, and an entry whose
id / name and group / path / role / violation and location is already there is updated in place.
Any other value is replaced. Only the two blocks change; the rest of the file stays byte for byte.
"""
import datetime
import json
import pathlib
import re
import select
import shutil
import subprocess
import sys

BLOCKS = ("checklist", "report")
IDENTITY = (("id",), ("name", "group"), ("name",), ("path",), ("role",), ("violation", "location"))


class Problem(Exception):
    pass


def block_span(html, block):
    opening = '<script type="application/json" id="%s">\n' % block
    # The tag stands alone on its line; the file's own help text mentions it too, inside a sentence.
    start = 0 if html.startswith(opening) else html.find("\n" + opening) + 1
    if start == 0 and not html.startswith(opening):
        raise Problem("no %s block in this file: is it a check-list.html of the katachi skill?" % block)
    begin = start + len(opening)
    end = html.find("\n</script>", begin)
    if end < 0:
        raise Problem("the %s block has no closing </script> on a line of its own" % block)
    return begin, end


def load(html):
    data = {}
    for block in BLOCKS:
        begin, end = block_span(html, block)
        try:
            data[block] = json.loads(html[begin:end])
        except ValueError as error:
            raise Problem("the %s block is not valid JSON: %s" % (block, error))
    return data


def dump(value):
    text = json.dumps(value, indent=2, ensure_ascii=False)
    # A "</script>" or "<!--" inside a string would end the block early in a browser.
    return re.sub(r"<(?=/|!--|script)", r"\\u003c", text, flags=re.I)


def save(path, html, data):
    for block in BLOCKS:
        begin, end = block_span(html, block)
        html = html[:begin] + dump(data[block]) + html[end:]
    with open(path, "w", encoding="utf-8", newline="") as file:
        file.write(html)


def same_entry(old, new):
    for keys in IDENTITY:
        if all(key in new for key in keys):
            return all(old.get(key) == new[key] for key in keys)
    return old == new


def shape_problems(value, example, where):
    """What in value the page could not show: a key the example does not have, or a value of another type."""
    if isinstance(example, list):
        if not isinstance(value, list):
            return ["%s takes an array" % where]
        return []
    if not isinstance(example, dict):
        return ["%s takes one value, not %s" % (where, "an array" if isinstance(value, list) else "an object")] if isinstance(value, (list, dict)) else []
    if not isinstance(value, dict):
        return ["%s takes an object" % where]
    unknown = [key for key in value if key not in example]
    found = ["%s has no %s (it has %s)" % (where, ", ".join(unknown), ", ".join(example))] if unknown else []
    for key in value:
        if key in example and value[key] is not None:
            found += shape_problems(value[key], example[key], where + "." + key)
    return found


def merged(old, new, where):
    if isinstance(old, dict) and isinstance(new, dict):
        result = dict(old)
        for key, value in new.items():
            result[key] = merged(old[key], value, where + "." + key) if key in old else value
        return result
    if isinstance(old, list):
        if not isinstance(new, list):
            raise Problem("%s is a list, so it takes a JSON array" % where)
        if not all(isinstance(entry, dict) for entry in old + new):
            return new
        result = list(old)
        for entry in new:
            at = next((i for i, there in enumerate(result) if same_entry(there, entry)), None)
            if at is None:
                result.append(entry)
            else:
                result[at] = {**result[at], **entry}
        return result
    if isinstance(old, dict):
        raise Problem("%s is an object, so it takes a JSON object" % where)
    return new


def example_of(html, block):
    """The filled-in example the template keeps in an HTML comment after each block."""
    begin = html.find("<!--", block_span(html, block)[1])
    text = html[html.find("{", begin):html.find("-->", begin)]
    return json.loads(text[:text.rfind("}") + 1])


def check_merge(html, new):
    if not isinstance(new, dict):
        raise Problem('merge takes an object: {"checklist": {...}, "report": {...}}')
    unknown = [block for block in new if block not in BLOCKS]
    if unknown:
        raise Problem("the outermost keys are checklist and report, not %s" % ", ".join(unknown))
    template = load(html)
    found = []
    for block, value in new.items():
        example = example_of(html, block)
        for key, entry in (value.items() if isinstance(value, dict) else [(None, None)]):
            if key not in template[block]:
                found.append("%s has no %s (it has %s)" % (block, key, ", ".join(template[block])))
            elif key in ("meta", "overview", "architecture"):
                found += shape_problems(entry, {**template[block][key], **example.get(key, {})}, "%s.%s" % (block, key))
            elif isinstance(template[block][key], list) and not isinstance(entry, list):
                found.append("%s.%s takes an array" % (block, key))
            elif isinstance(template[block][key], list):
                known = {field for there in example.get(key) or [] if isinstance(there, dict) for field in there}
                unknown = sorted({field for new_entry in entry if isinstance(new_entry, dict) for field in new_entry} - known)
                if known and unknown:
                    found.append("an entry of %s.%s has no %s (it has %s)" % (block, key, ", ".join(unknown), ", ".join(sorted(known))))
                    if key == "roles" and "documented" in unknown:
                        # 1-2 decides which Roles get `documented = false`, and a small model wrote the decision here.
                        found.append("`documented = false` goes into the definition (3-2), not into the page: leave the key out")
    if found:
        raise Problem("; ".join(found))


def resolve(data, path):
    """The (container, key) a path names, so that it can be read and replaced."""
    parts = re.findall(r"([^.\[\]]+)|\[([^\]]+)\]", path)
    container, key, value = None, None, data
    for name, selector in parts:
        container = value
        if name:
            if not isinstance(value, dict) or name not in value:
                raise Problem("there is no %s in %s" % (name, path))
            key = name
        elif selector.isdigit() and isinstance(value, list) and int(selector) < len(value):
            key = int(selector)
        else:
            field, _, wanted = selector.partition("=")
            found = [i for i, entry in enumerate(value or []) if isinstance(entry, dict) and str(entry.get(field)) == wanted]
            if len(found) != 1:
                raise Problem("[%s] matches %d entries in %s" % (selector, len(found), path))
            key = found[0]
        value = container[key]
    if container is None:
        raise Problem("a path starts with checklist or report")
    return container, key


def read_stdin():
    # Without a pipe or a here-document the read would wait for ever.
    waiting = sys.stdin.isatty()
    if not waiting and sys.platform != "win32":
        waiting = not select.select([sys.stdin], [], [], 10)[0]
    if waiting:
        raise Problem("this command reads JSON from stdin, and nothing came: pipe it in, or use <<'JSON' or < file")
    text = sys.stdin.read()
    try:
        return json.loads(text)
    except json.JSONDecodeError as error:
        near = text[max(0, error.pos - 60):error.pos] + " >>> here >>> " + text[error.pos:error.pos + 30]
        hint = " (the object was already closed before this: one closing bracket too many, or two objects)" if error.msg == "Extra data" else ""
        raise Problem("stdin is not valid JSON: %s%s: %s" % (error, hint, " ".join(near.split())))


def items(data):
    return [(step, item) for step in data["checklist"]["steps"] for item in step["items"]]


def summary(data):
    lines = ["done: " + (" ".join(i["id"] for _, i in items(data) if i["done"]) or "nothing yet")]
    lines += ["warning on step %s: %s" % (s["id"], s["warning"]) for s in data["checklist"]["steps"] if s.get("warning")]
    for block in BLOCKS:
        for key, value in data[block].items():
            if key == "steps":
                continue
            size = "%d entries" % len(value) if isinstance(value, list) else None
            if isinstance(value, dict):
                size = "%d of %d filled in" % (sum(1 for v in value.values() if v not in (None, [], "")), len(value))
            lines.append("%s.%s: %s" % (block, key, size or ("filled in" if value else "empty")))
    return "\n".join(lines)


def moved_roles(roles):
    """Roles a merge added a second time, because their group changed. A Role of the same name for other files is fine."""
    groups = {}
    for role in roles:
        groups.setdefault(role.get("name"), []).append(role)
    for name, same in groups.items():
        layouts = [json.dumps(role.get("layout")) for role in same]
        if len(set(layouts)) < len(layouts) or (len(same) > 1 and not all(role.get("layout") for role in same)):
            yield name, [str(role.get("group")) for role in same]


def left(data):
    checklist, report = data["checklist"], data["report"]
    found = ["%s is not done: %s" % (i["id"], i["label"]) for s, i in items(data) if not s.get("optional") and not i["done"]]
    if found and checklist["meta"].get("route") == ONE_PAGE:
        # The items are worded for the step-by-step route ("refactored and compared the logs"). A small model on the
        # one-page route read each as work it had not done, marked the others by hand and reported an unfinished setup.
        # So on that route the items are not listed one by one: they are one thing to do.
        found = ["%d items of the page are not marked. They are the work of sections 2 to 6 of small-project.md: once the check "
                 "ran, you saw every constraint fail and the page is filled in, `done all` marks them, all of them. "
                 "Then run `left` again" % len(found)]
    elif found:
        found.append("on the one-page setup (small-project.md) the items above are the work of its sections 2 to 6: "
                     "when those are done, `done all` marks them, then run `left` again. On the step-by-step route, do each item")
    for name, group in (("checklist.meta", checklist["meta"]), ("report.meta", report["meta"]), ("report.overview", report["overview"])):
        found += ["%s.%s is empty" % (name, key) for key, value in group.items()
                  if value in (None, "", []) and not (key == "gitRoot" and checklist["meta"].get("git") == "no")]
    found += ["report.architecture.%s is empty" % key for key in ("name", "rationale") if not report["architecture"].get(key)]
    found += ["report.%s is empty" % key for key in ("modules", "directoryTree", "roles") if not report[key]]
    if not checklist["preferences"]:
        found.append("checklist.preferences is empty")
    for name, there in moved_roles(report["roles"]):
        found.append("%s is there more than once (in %s): set report.roles without the old one" % (name, ", ".join(there)))
    try:  # a `set report.roles` with the few Roles that have a rule replaced the list, and 4 of 33 Roles were left
        lacking = [role["name"] for role in roles_of(data, {}) if role["name"] not in {there.get("name") for there in report["roles"]}]
    except Problem:
        lacking = []
    if lacking and report["roles"]:
        found.append("report.roles lacks %d Role(s) of the definition (%s): run `roles`, which adds them and keeps what the others hold"
                     % (len(lacking), ", ".join(lacking[:6]) + (" ..." if len(lacking) > 6 else "")))
    for role in report["roles"]:
        name = role.get("name") or "a Role without a name"
        # A Role for one fixed file (README.md) has no naming rule to write down.
        fixed = role.get("layout") and not re.search(r"[*$]|capture", json.dumps(role["layout"]))
        required = [key for key in ("importance", "name", "layout", "naming", "group") if not (fixed and key == "naming")]
        if role.get("constraintOnly"):
            required = ["importance", "name", "note"]  # a rule on build files: gradle() says where they are
        found += ["%s has no %s" % (name, key) + (
            # Asked for without a word on what it is, it sent runs back to the pages: the page has no `naming` in its example.
            ": what its files are called, in a word or as a pattern (\"*ViewModel.kt\", \"any name\"). Merge "
            "{ \"report\": { \"roles\": [ { \"name\": \"%s\", \"group\": \"%s\", \"naming\": \"…\" } ] } }" % (name, role.get("group") or "")
            if key == "naming" else "") for key in required if not role.get(key)]
        for key in ("allowed", "forbidden"):
            loose = [rule for rule in role.get(key) or [] if not (isinstance(rule, dict) and rule.get("by"))]
            if loose:
                found.append("%s.%s: %d rules do not say how they are checked (by / how, %s)" % (
                    name, key, len(loose), "section 6 of small-project.md" if checklist["meta"].get("route") == ONE_PAGE else "3-4",
                ))
    if report["roles"] and not any(role.get("allowed") or role.get("forbidden") for role in report["roles"]):
        # A definition that only says where files go passed as a finished setup, with the rules of AGENTS.md unwritten.
        module = entry_of(data)[0]
        build = text_of(module / "build.gradle.kts") + text_of(module / "build.gradle")
        if build and "konsist" not in build.lower():
            # Without Konsist there is no constraint to write: the sentence below sent a run to write one twice.
            found.append("no Role has a rule: this setup has no Konsist, so nothing checks what a file contains. Record each rule "
                         "of the project's documents on its Role in report.roles as it is, `by` `none` with `how` "
                         "\"not checked: no Konsist\" (one `allowed` entry that says so where the documents have none), "
                         "and name them in your final message")
        else:
            found.append("no Role has a rule: write the constraints for the rules of the project's documents (small-project.md 4 "
                         "\"Constraints\", or 3-4), see them fail, and record them in report.roles. Only where the documents "
                         "and the code have none: one `allowed` entry with `by` `none` that says so")
    for block in BLOCKS:
        open_ids = [q.get("id", "?") for q in data[block]["questions"] if q.get("id") not in data[block]["answers"]]
        if open_ids:
            found.append("for the user, not for you: %s questions without an answer: %s" % (block, " ".join(open_ids)))
    return "\n".join(found) or "nothing is left"


# What the page must hold once an item is done: a "done" right after a merge that failed would hide the failure.
WRITTEN_BY = {
    "0-2": ("checklist.meta.git", "report.meta.projectName"),
    "1-2": ("report.overview.language", "report.architecture.name", "report.modules", "report.roles"),
    "1-3": ("checklist.preferences",),
}


def done_without_data(data):
    found = []
    for _, item in items(data):
        for path in WRITTEN_BY.get(item["id"], ()) if item["done"] else ():
            container, key = resolve(data, path)
            if container[key] in (None, "", [], {}):
                found.append("%s (%s)" % (path, item["id"]))
    return found


PLACES = (".local", ".tmp", "tmp", ".scratch")
ONE_PAGE = "setup/small-project.md"  # checklist.meta.route of a setup that follows that page
SMALL = 2000  # source files: up to here one agent reads the project and writes the definition in one pass (measured
# at 437, 545, 753, 1227 and 1859 files; at 753 and 1227 the step pages gave a small model 0.75 to 0.92 and 67 KB or
# more, this page 0.83 to 1.0 and 26 KB)
# The one-page setup has no run with an empty definition, keeps no log before a refactoring and asks nobody. The items
# said so all the same, and a model that would not mark what it had not done reported an unfinished setup; marked,
# the page told the user of work nobody did. So on that route the page gets the items of that route (None: no such item).
ONE_PAGE_ITEMS = {
    "en": {
        "1-3": "Recorded the writing preferences (the recommended values, where nobody was there to ask)",
        "2-2": None,
        "3-1": None,
        "3-2": "Wrote the architecture { } definition (where files go)",
        "3-3": "Split the definition into a file for each Role and group, wrote the descriptions, and dealt with the advice of katachi lint",
    },
    "ja": {
        "1-3": "書き方の方針を preferences に記録した（聞ける人がいないときは推奨の値）",
        "2-2": None,
        "3-1": None,
        "3-2": "architecture { } 定義（ファイルの置き場所）を書いた",
        "3-3": "定義を Role・group ごとのファイルに分け、説明を書き、katachi lint の指摘に対応した",
    },
}
KOTEST_STYLES = ("Fun", "String", "Should", "Describe", "Behavior", "Word", "Free", "Feature", "Expect", "Annotation")


def for_one_page(data, html):
    """What an earlier session marked stays as it said: only the open items change."""
    language = re.search(r'<html lang="(\w+)"', html)
    labels = ONE_PAGE_ITEMS.get(language.group(1) if language else "en", ONE_PAGE_ITEMS["en"])
    for step in data["checklist"]["steps"]:
        step["items"] = [
            {**item, "label": labels[item["id"]]} if item["id"] in labels and not item["done"] else item
            for item in step["items"] if item["done"] or labels.get(item["id"], "") is not None
        ]


def output_of(*command):
    """What a command prints, or None when it is not there or fails."""
    try:
        # On Windows katachi is a .bat, which only its full name starts.
        done = subprocess.run([shutil.which(command[0]) or command[0], *command[1:]], capture_output=True, encoding="utf-8", errors="replace")
    except OSError:
        return None
    return done.stdout.strip() if done.returncode == 0 else None


def hidden(place):
    return output_of("git", "check-ignore", place + "/") is not None


def text_of(path):
    try:
        return pathlib.Path(path).read_text(encoding="utf-8", errors="replace")
    except OSError:
        return ""


def preferences(files):
    """The recommended values of 1-3 for this project."""
    builds = [name for name in files if name.endswith((".gradle", ".gradle.kts", ".versions.toml"))]
    framework = "junit5"
    if any("kotest" in text_of(name) for name in builds):
        tests = "\n".join(text_of(name) for name in files if name.endswith(("Test.kt", "Spec.kt")))
        used = [style for style in KOTEST_STYLES if re.search(r"\b%sSpec\b" % style, tests)]
        framework = "kotest-" + used[0].lower() if len(used) == 1 else "kotest"
    return {
        "nestedGroups": "yes", "testFramework": framework,
        "dependencyStyle": "catalog" if "gradle/libs.versions.toml" in files else "literal",
        "constraintNames": "plain", "oneRolePerFile": "yes",
    }


def tree_of(files):
    """The report's directoryTree: a chain of single directories on one line, long directories cut short."""
    root = {}
    for name in files:
        at = root
        for part in name.split("/"):
            at = at.setdefault(part, {})
    lines = []

    def walk(directory, indent):
        leaves = [name for name, below in directory.items() if not below]
        for name in leaves[:8]:
            lines.append(indent + name)
        if len(leaves) > 8:
            lines.append("%s… (%d more files)" % (indent, len(leaves) - 8))
        for name, below in directory.items():
            while len(below) == 1 and next(iter(below.values())):
                child = next(iter(below))
                name, below = name + "/" + child, below[child]
            if below:
                lines.append(indent + name + "/")
                walk(below, indent + "  ")

    walk(root, "")
    return "\n".join(lines[:300] + (["…"] if len(lines) > 300 else []))


def tracked_files(root, git):
    listed = output_of("git", "-c", "core.quotePath=false", "ls-files") if git else None
    return listed.splitlines() if listed is not None else sorted(
        found.relative_to(root).as_posix() for found in root.rglob("*")
        if found.is_file() and not {".git", ".gradle", "build", "install-katachi"} & set(found.relative_to(root).parts)
    )


BRIEF_FROM = 300  # tracked files from which the list is a tree and a long directory is not printed in full (below it: every name, a line for each directory)
LONG = 12  # files in one directory


def brief(names, long=LONG, keep=8):
    """A long directory: names that end alike as one pattern with a count and two of them, of the rest the first eight."""
    groups = {}
    for name in names:
        ending = re.search(r"[A-Z][a-z0-9]*(\.[A-Za-z0-9]+)$", name)
        groups.setdefault(ending.group(0) if ending else None, []).append(name)
    alike = {ending: members for ending, members in groups.items() if ending and len(members) >= 4}
    words = ["*%s x%d (%s ...)" % (ending, len(members), " ".join(members[:2])) for ending, members in alike.items()]
    rest = [name for name in names if not any(name in members for members in alike.values())]
    if len(rest) > long:
        rest = rest[:keep] + ["(+%d)" % (len(rest) - keep)]
    return words + rest


def listing(files):
    """The paths, one line for each directory: a path of 60 characters is not printed once for every file in it."""
    directories = {}
    for name in files:
        directory, _, base = name.rpartition("/")
        # A name with a space is put in quotes. Two such files (a PDF among the documents) once turned the whole list
        # of a real project into one line for each file: 61 KB.
        directories.setdefault(directory, []).append('"%s"' % base if " " in base else base)
    whole = directories
    if len(files) >= BRIEF_FROM:
        directories = {directory: brief(names) if len(names) > LONG else names for directory, names in directories.items()}
    as_tree = tree(files, directories)
    if len(files) < BRIEF_FROM:
        flat = "\n".join(("%s/: %s" % (directory, " ".join(names))) if directory else " ".join(names) for directory, names in directories.items())
        # A small project is a tree where that saves something: modules with a long package path each (211 files: 12.8 -> 10.3 KB).
        return as_tree if len(flat.encode("utf-8")) - len(as_tree.encode("utf-8")) >= SAVES else flat
    if len(as_tree.encode("utf-8")) <= BUDGET:
        return as_tree
    # Still long: of a directory with more than six files, four names and the count of the rest.
    return tree(files, {directory: brief(names, 6, 4) if len(names) > 6 else names for directory, names in whole.items()})


# Bytes of the tree from which its directories are cut harder (a real project of 451 sources came to 61 KB as one line
# for each directory). The tree is the form from BRIEF_FROM files on: it was a quarter to two thirds shorter in every
# project tried (456 files: 11.3 KB -> 4.2 KB), and 25 of 26 runs with it were as good as the runs without.
BUDGET = 16000
SAVES = 1000  # bytes the tree has to be shorter by, for a project below BRIEF_FROM files to get it
SOURCE = (".kt", ".java", ".kts", ".groovy")


def tree(files, directories):
    """The list of a project of many directories: a path is printed once and what is below it indented under it, and a
    directory with no source file anywhere below it (documents, test resources, a web site) is one line with counts.
    Names that do not repeat are not cut by `brief`, and one line for each directory repeated a long path 600 times."""
    below = {}  # directory -> the files in it and under it, how many of them are source, and their endings
    for name in files:
        parts = name.split("/")[:-1]
        base = name.rsplit("/", 1)[-1]
        ending = "." + base.rsplit(".", 1)[1] if "." in base[1:] else "(no extension)"
        for depth in range(len(parts) + 1):
            count = below.setdefault("/".join(parts[:depth]), [0, 0, {}])
            count[0] += 1
            count[1] += name.endswith(SOURCE)
            count[2][ending] = count[2].get(ending, 0) + 1
    children = {}
    for directory in below:
        if directory:
            children.setdefault(directory.rpartition("/")[0], []).append(directory)
    lines = []

    def walk(directory, shown, indent):
        """`shown` is what the line above already says of this path."""
        own = directories.get(directory)
        kids = children.get(directory, [])
        label = directory[len(shown):].lstrip("/")
        # Only a big one: the two files of `.github` or the catalog in `gradle` get Roles by their names, and a run
        # that has to list them itself pays a whole round for it.
        if directory and not below[directory][1] and below[directory][0] > LONG:
            kinds = sorted(below[directory][2].items(), key=lambda kind: -kind[1])
            lines.append("%s%s/**: %d files, no source (%s)" % (indent, label, below[directory][0], " ".join("%s x%d" % kind for kind in kinds[:6])))
            return
        if directory and not own and len(kids) == 1:
            return walk(kids[0], shown, indent)  # a/b/c with nothing in a and b: one line for the three
        if directory:
            lines.append("%s%s/%s" % (indent, label, ": " + " ".join(own) if own else ""))
            shown, indent = directory, indent + "  "
        elif own:
            lines.append(" ".join(own))
        for kid in kids:
            walk(kid, shown, indent)

    walk("", "", "")
    return "\n".join(lines)


def source_count(files):
    return sum(1 for name in files if name.endswith((".kt", ".java", ".kts", ".groovy")) and not name.endswith(".gradle.kts"))


def start(language, module, again=False):
    assets = pathlib.Path(__file__).resolve().parent.parent / "assets" / language / "check-list.html"
    if not assets.is_file():
        raise Problem("the language is en or ja, not %s" % language)
    settings = [name for name in ("settings.gradle.kts", "settings.gradle") if pathlib.Path(name).is_file()]
    if not settings:
        raise Problem("there is no settings.gradle(.kts) here: run this in the Gradle root directory")
    for place in PLACES:
        there = pathlib.Path(place, "install-katachi", "check-list.html")
        if there.is_file():
            # An earlier session stopped here. Say where to go on, so that the agent neither starts over nor has to
            # guess the size of the project to choose its page.
            with open(there, encoding="utf-8", newline="") as file:
                data = load(file.read())
            open_items = [item["id"] for section, item in items(data) if not section.get("optional") and not item["done"]]
            if all(line.startswith("for the user") or line == "nothing is left" for line in left(data).splitlines()):
                # The page of a setup that is over stays in the project. A request for a new rule is not a setup to go on with.
                print("%s is the page of a finished setup: every item is marked and nothing is left, so there is nothing to go on "
                      "with. A change of the project -> references/add-and-update/README.md, a failing check -> "
                      "references/fix-violations/README.md, a trial task, CI or generated documentation -> 6-A, 6-B or 6-C in "
                      "references/setup/step6/" % there.as_posix())
                return 0
            sources = source_count(tracked_files(pathlib.Path.cwd(), output_of("git", "rev-parse", "--show-toplevel")))
            print("%s is there already (made %s): a setup is under way here. Go on from it, do not start over" % (
                there.as_posix(), data["checklist"]["meta"].get("ranAt") or "at an unknown time",
            ))
            if sources <= SMALL and data["checklist"]["meta"].get("route") != ONE_PAGE:
                data["checklist"]["meta"]["route"] = ONE_PAGE
                with open(there, encoding="utf-8", newline="") as file:
                    html = file.read()
                for_one_page(data, html)
                save(there, html, data)
            if sources <= SMALL:
                # The ids of the open items are the names of the step pages: listing them here sent a small model
                # to those pages, 65 KB more than the one page it needs.
                print("source files: %d -> read references/setup/small-project.md and no step page: the %d items that are not done "
                      "are the work of its sections, from its paragraph on a setup that stopped half way" % (sources, len(open_items)))
            else:
                print("not done: %s (`%s left` says what each one is)" % (" ".join(open_items) or "nothing", there.as_posix()))
                print("source files: %d -> references/setup/README.md, from its paragraph on a setup that stopped half way" % sources)
            return
    applied = None if again else next((
        name for name in tracked_files(pathlib.Path.cwd(), output_of("git", "rev-parse", "--show-toplevel"))
        if name.endswith((".gradle.kts", ".gradle")) and re.search(r"me\.tbsten\.katachi|plugins\.katachi", text_of(name))
    ), None)
    if applied:
        # A request to add a rule or to fix the check, in a project that has katachi: a small model ran `start` all the same,
        # got a new page and the setup's 19 KB to read. Say that this is not a setup before anything is made.
        raise Problem(
            "katachi is set up here already (%s applies its plugin) and no setup's check-list.html is left: `start` is for a setup, "
            "and this is not one. Take the row of SKILL.md's table that fits the request: a change of the project -> "
            "references/add-and-update/README.md, a failing check -> references/fix-violations/README.md. Only when the setup "
            "itself was never finished (the definition is still the empty one): `start %s --again`" % (applied, language)
        )
    version = output_of("katachi", "--version")
    if version is None:
        raise Problem("the katachi command is not there or does not run: read references/setup/without-the-katachi-command.md, and no other page before it")

    root, git = pathlib.Path.cwd(), output_of("git", "rev-parse", "--show-toplevel")
    place = next((place for place in PLACES if git and hidden(place)), None)
    workdir = (place or "tmp") + "/install-katachi"
    if git and not place:
        # Not ignored, it would be an [UnexpectedDirectory] of the check. This file belongs to the clone and is never committed.
        exclude = pathlib.Path(output_of("git", "rev-parse", "--git-path", "info/exclude"))
        line = "/" + (root.resolve() / workdir).relative_to(pathlib.Path(git).resolve()).as_posix() + "/"
        try:
            exclude.parent.mkdir(parents=True, exist_ok=True)
            before = text_of(exclude)
            exclude.write_text(before + ("" if before.endswith("\n") or not before else "\n") + line + "\n", encoding="utf-8")
            print("git now leaves out %s: the line %s in %s, only in this clone" % (workdir, line, exclude.as_posix()))
        except OSError as error:
            # A sandbox that keeps .git read-only. The setup goes on; only this one line is left to do.
            print("TO DO, with the permission to write into .git: add the line %s to %s (%s). Until then the check reports %s as [UnexpectedDirectory]" % (
                line, exclude.as_posix(), error.strerror or error, workdir,
            ))
    page = root / workdir / "check-list.html"
    (page.parent / "tmp").mkdir(parents=True, exist_ok=True)
    shutil.copyfile(assets, page)

    doctor = subprocess.run([shutil.which("katachi"), "doctor", "--lang", language], capture_output=True, encoding="utf-8", errors="replace")
    kotlin = re.search(r"Kotlin: *([0-9][^\s(（]*)", doctor.stdout)
    files = tracked_files(root, git)
    name = re.search(r"rootProject\.name\s*=\s*[\"']([^\"']+)", text_of(settings[0]))
    now = datetime.datetime.now().astimezone()
    with open(page, encoding="utf-8", newline="") as file:
        html = file.read()
    data = load(html)
    data["checklist"]["meta"].update({
        "workdir": workdir, "moduleDir": module, "version": version.split()[-1], "projectRoot": str(root),
        "ranAt": now.strftime("%Y-%m-%d %H:%M %Z"), "kotlin": kotlin.group(1) if kotlin else None, "git": "yes" if git else "no",
        "route": ONE_PAGE if source_count(files) <= SMALL else "setup/README.md",
    })
    data["checklist"]["preferences"] = preferences(files)
    data["report"]["meta"].update({
        "projectName": name.group(1) if name else root.name, "analyzedAt": now.isoformat(timespec="seconds"),
        "fileCount": len(files), "gradleRoot": str(root), "gitRoot": git,
    })
    data["report"]["directoryTree"] = tree_of(files)
    for _, item in items(data):
        if item["id"] in ("0-1", "0-2"):
            item["done"] = True
    if data["checklist"]["meta"]["route"] == ONE_PAGE:
        for_one_page(data, html)
    save(page, html, data)

    sources = source_count(files)
    # First and last: an agent that cuts the long output with `head` or `tail` still learns which page to read.
    route = "source files: %d -> %s" % (sources, "references/setup/small-project.md" if sources <= SMALL else "the table in references/setup/README.md, from 1-1 on")
    number = re.match(r"(\d+)\.(\d+)", kotlin.group(1)) if kotlin else None
    if number and (int(number.group(1)), int(number.group(2))) < (2, 2):
        # A run that met the warning of doctor searched the skill for what to do and opened step pages for the commands.
        route = "Kotlin %s is too old for katachi -> references/setup/when-kotlin-is-too-old.md, before any other page (after it: %s)" % (kotlin.group(1), route)
    print(route)
    print("made %s/check-list.html (0-1 and 0-2 are done, preferences hold the recommended values)" % workdir)
    print("\n".join(line for line in (doctor.stdout + doctor.stderr).splitlines() if not line.startswith("Picked up")).strip())
    if not kotlin:
        print("doctor found no Kotlin version: pass --kotlin <version> to scaffold")
    if not git:
        print("not a git repository: the changes cannot be undone, so tell the user to back up first. The check learns what to "
              "leave out from git, so `.gitignore` does nothing here: `.gradle`, `.kotlin` and `tmp` (the working directory is in it) "
              "each get a Role of their own whose layout is `\"<name>\".ignore()`, and the `.gitignore` that scaffold writes into "
              "the verification module goes into the Role of `.gitignore`")
    loose = output_of("git", "ls-files", "--others", "--exclude-standard", "--directory", "--no-empty-directory") if git else None
    if loose:
        print("not tracked and not ignored, so the check sees them too:\n  " + loose.replace("\n", "\n  "))
    if git and not hidden(".kotlin") and not (kotlin and kotlin.group(1).startswith("1.")):
        print("`.kotlin` is not in .gitignore and Gradle makes it in the first run: the definition gets a Role whose layout is `\".kotlin\".ignore()`")
    if sources <= SMALL and len(files) <= 3 * SMALL:
        cut = len(files) >= BRIEF_FROM and "; a long directory is cut: `*Dto.kt x21 (...)` is 21 files that end alike with two of them, `(+9)` is 9 more files" or ""
        listed = listing(files)
        if any(" " in name for name in files):
            cut += "; a name with a space in it is in quotes"
        if "\n  " in listed:
            cut += "; an indented line is below the directory above it"
        if "/**: " in listed:
            cut += "; `docs/**: 40 files, no source` is a directory without a source file anywhere in it (`git ls-files docs` lists it)"
        print("tracked files: %d (a directory, then its files%s)" % (len(files), cut))
        print(listed)
    else:
        print("tracked files: %d" % len(files))
    # The last line, where SKILL.md says the page is named: after the list a small model did not find it.
    print(route)
    return 0


DEFINITION = "build/katachi/internalDefinitionJson/definition.json"
BUILT_IN = "KatachiDefinition"  # the group katachiDefinition() declares: Roles of katachi, not of the project


def roles_of(data, importance):
    """The Roles as the definition declares them: `katachi lint` leaves them in a JSON file of the module."""
    meta = data["checklist"]["meta"]
    path = pathlib.Path(meta.get("projectRoot") or ".", meta.get("moduleDir") or "architecture-test", DEFINITION)
    by_hand = "write report.roles with merge (`example report.roles` shows an entry)"
    if not path.is_file():
        raise Problem("no %s: run `katachi lint` first, then this again. If it stays away, %s" % (path.as_posix(), by_hand))
    try:
        definition = json.loads(text_of(path))
    except ValueError as error:
        raise Problem("%s is not valid JSON (%s): %s" % (path.as_posix(), error, by_hand))
    if definition.get("schemaVersion") != 1 or not isinstance(definition.get("roles"), list):
        raise Problem("%s has a shape this script does not know: %s" % (path.as_posix(), by_hand))
    wrong = [name for name in importance if name not in {role.get("name") for role in definition["roles"]}]
    if wrong:
        raise Problem("no Role %s in the definition. Give the name alone, without its group: %s" % (
            ", ".join(wrong), " ".join(role.get("name") or "?" for role in definition["roles"] if not role.get("declaredByGradle")),
        ))
    found = []
    for role in definition["roles"]:
        groups = role.get("groupPath") or []
        if role.get("declaredByGradle") or groups[:1] == [BUILT_IN]:
            continue
        files = [line for line in role.get("layout") or [] if line.get("kind") == "File"] or (role.get("layout") or [])[-1:]
        paths = [line.get("path") or "" for line in files]
        # The first path whose name can vary: a Role of one fixed file and a pattern (buildSrc) has a naming too.
        varying = next((path for path in paths if re.search(r"[*?]", path)), None)
        # `**/.gitignore`: the name of a dotfile is all extension, and an empty naming was asked for again by `left`.
        naming = (lambda name: name.rsplit(".", 1)[0] or name)(pathlib.PurePosixPath(varying).name) if varying else None
        found.append({
            "importance": importance.get(role["name"], 3), "name": role["name"], "group": ".".join(groups) or "(root)",
            "layout": ", ".join(paths), "naming": naming, "count": sum(line.get("matchedCount") or 0 for line in files),
        })
    return found


def build_rules(data):
    """The Roles of `gradle { }` that carry a constraint. `roles` leaves them out of its list, and a run that had written
    such a rule looked for the name of its entry in the log of the check."""
    try:
        definition = json.loads(text_of(entry_of(data)[0] / DEFINITION) or "{}")
    except ValueError:
        return []
    return [
        '{ "name": "%s", "group": "%s", "constraintOnly": true } (%s)' % (
            role.get("name"), ".".join(role.get("groupPath") or []), ", ".join('"%s"' % rule.get("name") for rule in role["constraints"]),
        )
        for role in definition.get("roles") or [] if role.get("declaredByGradle") and role.get("constraints")
    ]


OPT_IN = "@file:OptIn(ExperimentalKatachiApi::class)"
# An import of the header, and the words of its package: it is added to a file that uses one of them (no words:
# to every file). A file that needs none stays as it is.
HEADER = (
    ("me.tbsten.katachi.ExperimentalKatachiApi", ()),
    ("me.tbsten.katachi.dsl.*", ()),
    ("me.tbsten.katachi.dsl.gradle.*", ("gradle", "sourceSet", "mainSourceSet", "testSourceSet", "kotlin")),
    ("me.tbsten.katachi.dsl.kotlin.*", ("ktFile", "ktsFile")),
    ("me.tbsten.katachi.konsist.declarations.ktFileContent", ("ktFileContent",)),
)


def refuse_ignored_packages(entry):
    """A package of the definition named like build output (`build`, `out`) is ignored by git with it: the check is green
    here, the files are never committed, and it fails to compile for everyone else. Asked by `imports`, and again by
    `roles` and `done all`: a run that wrote such a package after its last `imports` ended without hearing of it."""
    every = [path.relative_to(entry.parent).as_posix() for path in sorted(entry.parent.rglob("*.kt"))]
    unseen = (output_of("git", "-C", str(entry.parent), "check-ignore", *every) or "").split("\n")
    unseen = sorted({line.rsplit("/", 1)[0] for line in unseen if "/" in line})
    if unseen:
        raise Problem("git ignores files of the definition (a line of .gitignore matches the directory %s): they would "
                      "never be committed. Rename that package, and the `package` and `import` lines with it"
                      % ", ".join(unseen))


def refuse_unsplit(data):
    """Two or more Roles or groups in one file of the definition, `Files not split` of lint. A small model read that
    advice, left the files as they were and ended with a question about it, or without a word. Asked by `roles` and
    `done all`, the commands every setup ends with. Not asked where the user chose `oneRolePerFile: no`."""
    if (data["checklist"].get("preferences") or {}).get("oneRolePerFile") == "no":
        return
    module, _ = entry_of(data)
    try:
        definition = json.loads(text_of(module / DEFINITION) or "{}")
    except ValueError:
        return  # `roles` says what is wrong with the file
    held = {}
    for kind in ("groups", "roles"):
        for declared in definition.get(kind) or []:
            name = (declared.get("declaredAt") or {}).get("fileName")
            top = (declared.get("qualifiedName") or "").split(".")[0] or (declared.get("groupPath") or [""])[0]
            if name and not declared.get("declaredByGradle") and top != BUILT_IN:
                held.setdefault(name, []).append(declared.get("name") or "?")
    # The JSON gives the name of a file without its directory: two files of one name cannot be told apart, so they are left.
    twice = [path.name for path in module.rglob("*.kt")]
    unsplit = ["%s (%s)" % (name, ", ".join(names)) for name, names in sorted(held.items()) if len(names) >= 2 and twice.count(name) <= 1]
    if unsplit:
        raise Problem("%d file(s) of the definition hold 2 or more Roles or groups: %s. Give each a file of its own "
                      "(`<Role>Role.kt`, `<Group>Group.kt`: its function and its private helpers), run `katachi lint`, "
                      "then this again. This is part of the setup, not a question for the user" % (len(unsplit), "; ".join(unsplit)))


def refuse_wide(data):
    """A Role whose layout takes every Kotlin or Java file of several packages at once: all below a main source set or a
    module (`kotlin / "**" / "*".ktFile()`), or all below a package that has two or more directories in it.
    In a real project of 451 sources every run of a small model wrote the modules so, the check passed, and a file put
    into a wrong package of the module passed with it. Not asked about: a `**` that reaches one directory below it,
    a name pattern, a test source set. A constraint does not excuse it, nor the common package written before `**`:
    runs that were refused did the one or the other and kept what the Role takes."""
    module, _ = entry_of(data)
    try:
        definition = json.loads(text_of(module / DEFINITION) or "{}")
    except ValueError:
        return
    root = pathlib.Path(data["checklist"]["meta"].get("projectRoot") or ".")
    listed = output_of("git", "-C", str(root), "-c", "core.quotePath=false", "ls-files", "--cached", "--others", "--exclude-standard")
    files = listed.splitlines() if listed is not None else tracked_files(root, False)
    wide = []
    for role in definition.get("roles") or []:
        if role.get("declaredByGradle") or (role.get("groupPath") or [""])[:1] == [BUILT_IN]:
            continue
        for line in role.get("layout") or []:
            path = line.get("path") or ""
            found = re.match(r"(.*?)/?\*\*/\*\.(kt|java)$", path)
            if not found or line.get("kind") != "File" or re.search(r"(^|/)(src/)?\w*[tT]est\w*(/|$)", found.group(1)):
                continue
            before = found.group(1).split("/") if found.group(1) else []
            language = max((index for index, part in enumerate(before) if part in ("kotlin", "java")), default=None)
            # The directories directly below the `**` that hold a file the line takes.
            taken = re.compile("^%s((?:[^/]+/)*)[^/]*\\.%s$" % (
                "".join(re.escape(part).replace("\\*", "[^/]*").replace("\\?", "[^/]") + "/" for part in before), found.group(2)))
            below = sorted({match.group(1).split("/")[0] for match in map(taken.match, files) if match} - {""})
            if language is None or not before[language + 1:] or len(below) >= 2:
                wide.append("%s (%s%s)" % (role.get("name") or "?", path, ": " + ", ".join(below[:4]) + (" ..." if len(below) > 4 else "") if below else ""))
    if wide:
        raise Problem("%d Role(s) take every file of several packages at once: %s. A file put into a wrong one of them "
                      "passes, so the check proves nothing there. Give each of those directories, or each kind of file, "
                      "a Role of its own (`kotlin / \"com/example/app/data\" / \"*\".ktFile()`; `\"**\"` only below one "
                      "of them, where the depth varies) or a name pattern (`\"**\" / \"*Rule\".ktFile()`), run `katachi lint`, "
                      "then this again. A constraint on such a Role does not change this, nor does the common package "
                      "before `\"**\"`. This is part of the setup, not a question for the user"
                      % (len(wide), "; ".join(wide[:8]) + (" and %d more" % (len(wide) - 8) if len(wide) > 8 else "")))


def entry_of(data):
    meta = data["checklist"]["meta"]
    module = pathlib.Path(meta.get("projectRoot") or ".", meta.get("moduleDir") or "architecture-test")
    return module, next(iter(sorted(module.glob("src/**/ProjectArchitecture.kt"))), None)


def imports(data):
    """Adds what a file of the definition lacks: the OptIn line, the imports of the header, and the import of a
    function another package of the definition declares (a nested group's, a Role's). A build that stops on one of
    them costs a whole round, and an agent that writes the files from one pattern forgets them in every file at once."""
    module, entry = entry_of(data)
    if entry is None:
        raise Problem("no ProjectArchitecture.kt below %s/src: `katachi scaffold` writes it" % module.as_posix())
    files = {}
    for path in sorted(entry.parent.rglob("*.kt")):
        if path == entry or path.name.endswith(("Role.kt", "Group.kt")):
            with open(path, encoding="utf-8", newline="") as file:
                files[path] = file.read()
    if len(files) == 1 and re.search(r"architecture\s*\{\s*\}", files[entry]):
        # Run before the definition is written, it gave the empty file a header, and the header the agent wrote
        # afterwards came on top of it: imports twice, and a build that stops.
        return ("the definition is still the empty one `katachi scaffold` wrote: nothing to add yet. "
                "Write it (section 4 of small-project.md); the command of section 5 runs this again")
    refuse_ignored_packages(entry)
    package_of = {path: re.search(r"^package\s+([\w.]+)", text, re.M) for path, text in files.items()}
    declared = {}  # a function other files can call -> the packages that declare one of that name
    for path, text in files.items():
        for name in re.findall(r"^(?:(?:public|internal)\s+)?fun\s+(?:[\w.]+\.)?(\w+)\s*\(", text, re.M):
            if package_of[path]:
                declared.setdefault(name, set()).add(package_of[path].group(1))
    problems, added = [], {}  # what was added -> the files that got it
    for path, text in files.items():
        if not package_of[path]:
            problems.append("%s has no package line: write it (the package equals the directory)" % path.name)
            continue
        package = package_of[path].group(1)
        # `katachiDefinition()` asks for the type on the entry. The page says so in a comment of its example, and runs
        # that missed it spent a whole check on `Expected: val projectArchitecture: Architecture`.
        typed = re.sub(r"^(val\s+projectArchitecture)\s*=\s*(architecture\b)", r"\1: Architecture = \2", text, count=1, flags=re.M) if path == entry else text
        typed, text = typed != text, typed
        # The call inside the quotes (`"*.ktFile()"`) compiles and matches nothing: 91 violations on a first check, in
        # 3 runs of 20, though the page names it twice. `"Main.kt".ktFile()` looks for Main.kt.kt.
        moved = re.sub(r'"([^"\n]*?)\.(\w*[fF]ile)\(\)"', r'"\1".\2()', text)
        moved = re.sub(r'"([^"\n]*?)\.(kt|kts)"\.(ktFile|ktsFile)\(\)', lambda found: found.group(0) if found.group(2) + "File" != found.group(3) else '"%s".%s()' % (found.group(1), found.group(3)), moved)
        moved, text = moved != text, moved
        there = set(re.findall(r"^import\s+(\S+)", text, re.M))
        # Without the import lines and what is between quotes: a word in a summary is not a call.
        body = re.sub(r'"[^"\n]*"', '""', re.sub(r"^(import|package)\s.*$", "", text, flags=re.M))
        own = set(re.findall(r"\bfun\s+(?:[\w.]+\.)?(\w+)\s*\(", body))
        called = set(re.findall(r"(?<![.\w])([a-z]\w*)\s*\(", body)) - own

        def lacks(name, words):
            if not words:
                # ProjectArchitecture.kt names what it imports of the DSL (scaffold wrote it so), and needs the rest
                # only where a Role or a group is written in it: `summary` and `documented` are extensions.
                named = name.endswith("dsl.*") and path == entry and "me.tbsten.katachi.dsl.architecture" in there
                return not named or bool(re.search(r"\b(summary|documented|description)\s*=|\.\s*(role|group)\s*\{", body))
            return any(re.search(r"\b%s\b" % word, body) and "%s.%s" % (name.rsplit(".", 1)[0], word) not in there for word in words)

        wanted = [name for name, words in HEADER if lacks(name, words)] + sorted(
            "%s.%s" % (next(iter(declared[name])), name) for name in called
            if len(declared.get(name, ())) == 1 and package not in declared[name]
        )
        if path == entry and re.search(r"\bprojectArchitecture\s*:\s*Architecture\b", body):
            wanted.append("me.tbsten.katachi.dsl.Architecture")
        if path == entry and "katachiDefinition" in called:
            # Its package is none of the header's: a run that left the import of the example out lost a whole check.
            wanted.append("me.tbsten.katachi.konsist.katachi.katachiDefinition")
        missing = [name for name in wanted if name not in there and name.rsplit(".", 1)[0] + ".*" not in there]
        lines = text.split("\n")
        block = ["import %s" % name for name in missing]
        if block:
            # After the last import below the package line, whatever stands above it (an OptIn over several lines,
            # a comment): the place was looked for from the top of the file once, and such a file ended the command.
            after = next(index for index, line in enumerate(lines) if re.match(r"package\s", line))
            for index in range(after + 1, len(lines)):
                if re.match(r"import\s", lines[index]):
                    after = index
                elif lines[index].strip() and not re.match(r"\s*(//|/?\*)", lines[index]):
                    break
            lines[after + 1:after + 1] = block if lines[after].startswith("import") else [""] + block
        opt_in = not re.search(r"^@file:OptIn\([^)]*ExperimentalKatachiApi", text, re.M)
        if opt_in and re.search(r"^@file:OptIn", text, re.M):
            problems.append("%s has an @file:OptIn without ExperimentalKatachiApi: add it there" % path.name)
            opt_in = False
        if opt_in:
            at = next(index for index, line in enumerate(lines) if re.match(r"package\s", line))
            lines[at:at] = [OPT_IN, ""]
        notes = (["`: Architecture` to `val projectArchitecture`"] if typed else []) + (
            ["nothing, but moved a call out of the quotes (`\"*\".ktFile()`, not `\"*.ktFile()\"` or `\"Main.kt\".ktFile()`)"] if moved else [])
        for what in ([OPT_IN] if opt_in else []) + block + notes:
            added.setdefault(what, []).append(path.name)
        if block or opt_in or typed or moved:
            with open(path, "w", encoding="utf-8", newline="") as file:
                file.write("\n".join(lines))
    if not added and not problems:
        return "every file of the definition has its header and its imports"
    return "\n".join(problems + ["added %s: %s" % (what, " ".join(names) if len(names) <= 3 else "%d files" % len(names)) for what, names in added.items()])


def with_roles(report, found, chosen):
    """What the page says in words stays; where the Role is and how many files it has comes from the definition."""
    kept = []
    for new in found:
        same = [old for old in report["roles"] if old.get("name") == new["name"]]
        old = next((old for old in same if old.get("group") == new["group"]), same[0] if len(same) == 1 else {})
        written = {key: value for key, value in old.items() if value not in (None, "", [])}
        mine = {key: written[key] for key in ("importance", "naming") if key in written and not (key == "importance" and new["name"] in chosen)}
        kept.append({**old, **new, **mine})
    gone = [old.get("name") for old in report["roles"] if not old.get("constraintOnly") and old.get("name") not in {new["name"] for new in found}]
    report["roles"] = kept + [old for old in report["roles"] if old.get("constraintOnly")]
    return gone


def without_drafts(report):
    """A session that stopped left the rules as words, before anyone decided how each is checked. On the one-page setup
    the definition is written by now and the merge after `roles` records its rules: what stayed of the draft was found
    only by `left`, and taking one entry out of the list cost the Roles their layout (`set` replaces the whole list)."""
    taken, kept = [], []
    for role in report["roles"]:
        loose = sum(1 for key in ("allowed", "forbidden") for rule in role.get(key) or [] if not (isinstance(rule, dict) and rule.get("by")))
        for key in ("allowed", "forbidden"):
            if loose and key in role:
                role[key] = [rule for rule in role[key] if isinstance(rule, dict) and rule.get("by")]
        whole = bool(loose and role.get("constraintOnly") and not (role.get("allowed") or role.get("forbidden")))
        if loose:
            taken.append("%s (%d%s)" % (role.get("name"), loose, ", the whole entry: a rule outside the Roles" if whole else ""))
        if not whole:
            kept.append(role)
    report["roles"] = kept
    return taken


def main(arguments):
    asked = any(argument in ("-h", "--help") for argument in arguments[:2])
    if asked or len(arguments) < 2:
        print(__doc__.strip())
        return 0 if asked else 2
    if arguments[0] == "start":
        rest = [argument for argument in arguments[2:] if argument != "--again"]
        return start(arguments[1], rest[0] if rest else "architecture-test", again="--again" in arguments[2:])
    path, command, rest = arguments[0], arguments[1], arguments[2:]
    with open(path, encoding="utf-8", newline="") as file:
        html = file.read()
    data = load(html)

    if command == "show":
        if not rest:
            print(summary(data))
        else:
            container, key = resolve(data, rest[0])
            print(json.dumps(container[key], indent=2, ensure_ascii=False))
        return 0
    if command == "example":
        block, _, key = (rest[0] if rest else "report").partition(".")
        if block not in BLOCKS:
            raise Problem("a path starts with checklist or report")
        value = example_of(html, block)
        if key:
            container, name = resolve({block: value}, rest[0])
            value = container[name]
        print(json.dumps(value, indent=2, ensure_ascii=False))
        return 0
    if command == "left":
        print(left(data))
        return 0
    if command == "imports":
        print(imports(data))
        return 0

    missing = []
    if command == "merge":
        new = read_stdin()
        check_merge(html, new)
        data = merged(data, new, "the file")
    elif command == "set" and rest:
        container, key = resolve(data, rest[0])
        new = read_stdin()
        for shape, name in ((list, "an array"), (dict, "an object")):
            if isinstance(container[key], shape) and not isinstance(new, shape):
                raise Problem("%s takes %s" % (rest[0], name))
        container[key] = new
    elif command == "roles":
        if entry_of(data)[1]:
            refuse_ignored_packages(entry_of(data)[1])
        refuse_unsplit(data)
        refuse_wide(data)
        wrong = [word for word in rest if not re.fullmatch(r"[^=]+=[1-5]", word)]
        if wrong:
            raise Problem("the importance of a Role is written Name=1 to Name=5, not %s" % ", ".join(wrong))
        chosen = {name: int(number) for name, number in (word.split("=") for word in rest)}
        gone = with_roles(data["report"], roles_of(data, chosen), chosen)
        drafts = without_drafts(data["report"])  # before the list is printed: it names what the page holds now
        print("%d Roles, as name=importance (group): %s" % (len(data["report"]["roles"]), ", ".join(
            "%s=%s (%s)" % (role["name"], role.get("importance"), role.get("group")) for role in data["report"]["roles"]
        )))
        for rule in build_rules(data):
            print("a rule on build files, not in this list. Its entry in the merge that follows starts: %s" % rule)
        if gone:
            print("taken out, the definition has no such Role: %s" % ", ".join(str(name) for name in gone))
        if drafts:
            print("taken out, the rules an earlier draft wrote without `by` and `how`: %s. The merge that follows "
                  "writes the rules as the definition has them" % ", ".join(drafts))
    elif command in ("done", "undone") and rest:
        known = {item["id"]: item for _, item in items(data)}
        if command == "done" and rest == ["all"]:
            if entry_of(data)[1]:
                refuse_ignored_packages(entry_of(data)[1])
            refuse_unsplit(data)
            refuse_wide(data)
            rest = [item["id"] for step, item in items(data) if not step.get("optional")]
            if data["checklist"]["meta"].get("route") == ONE_PAGE:
                if not data["report"]["roles"]:
                    # Marked all the same, "every item is marked" was the last thing a small model read:
                    # it ended there, with a page that held no Role.
                    raise Problem("nothing was marked: the page holds no Role yet. Section 6 of small-project.md comes first "
                                  "(`roles`, then the `merge`), then `done all`")
                print("every item is marked: they are the work of sections 2 to 6 of small-project.md")
            else:
                # Said by the script because a small model took the marks back one by one: the items read
                # like work it had not done (a run with an empty definition, a log kept before a refactoring).
                print("every item is marked, also the ones worded for the long route (a run with an empty definition, "
                      "a log kept before a refactoring): the sections of the one-page setup are their work. Leave the marks.")
        elif command == "done" and data["checklist"]["meta"].get("route") == ONE_PAGE and not all(name.startswith("6-") for name in rest):
            # A small model marked the items it took for its own work one by one, never ran `done all`,
            # and reported the setup as unfinished.
            print("on the one-page setup the items are not marked one by one: when sections 2 to 6 of small-project.md "
                  "are done, `done all` marks them, all of them")
        unknown = [name for name in rest if name not in known]
        if unknown:
            raise Problem("no item %s. The items are: %s" % (", ".join(unknown), " ".join(known)))
        for name in rest:
            known[name]["done"] = command == "done"
        if command == "done":
            missing = done_without_data(data)
    elif command == "warn" and rest:
        step = next((step for step in data["checklist"]["steps"] if step["id"] == rest[0]), None)
        if step is None:
            raise Problem("no step %s" % rest[0])
        step["warning"] = " ".join(rest[1:]) or None
    else:
        raise Problem("unknown command: %s (see --help)" % " ".join([command] + rest))
    save(path, html, data)
    print("written")
    if missing:
        print("But the page is still empty where these items write: %s. Did an earlier merge fail? Fill it in now." % "; ".join(missing))
    return 0


if __name__ == "__main__":
    for stream in (sys.stdin, sys.stdout, sys.stderr):
        if hasattr(stream, "reconfigure"):
            stream.reconfigure(encoding="utf-8")
    try:
        sys.exit(main(sys.argv[1:]))
    except BrokenPipeError:  # `show | head`
        sys.stderr.close()
        sys.exit(0)
    except (Problem, OSError) as problem:
        print("checklist.py: %s. Nothing was written." % problem, file=sys.stderr)
        sys.exit(1)
