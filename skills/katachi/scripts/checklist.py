#!/usr/bin/env python3
"""Read and write the two JSON blocks (checklist, report) of the setup's check-list.html.

  checklist.py start en|ja [DIR]       begin a setup, in the Gradle root: make the working directory, fill in what a
                                       command can tell, and print the project's files (DIR: the module, architecture-test)
  checklist.py FILE show [PATH]        print a block or one value of it (no PATH: what is filled in, in short)
  checklist.py FILE example [PATH]     print a filled-in example of a block (to see the keys and their types)
  checklist.py FILE merge < JSON       add to it: {"checklist": {...}, "report": {...}} on stdin
  checklist.py FILE set PATH < JSON    replace one value with the JSON on stdin (to remove an entry, say)
  checklist.py FILE roles [NAME=N...]  fill report.roles from the definition, after `katachi lint`: name, group, layout,
                                       naming and count of every Role. NAME=N: the importance of a Role (1 to 5, else 3)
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
    if found:
        # The items are worded for the step-by-step route. A small model on the one-page route read them as work
        # it had not done and reported an unfinished setup, so the place it looks at last says what they mean there.
        found.append("on the one-page setup (small-project.md) the items above are the work of its sections 2 to 6: "
                     "when those are done, `done all` marks them, then run `left` again. On the step-by-step route, do each item")
    for name, group in (("checklist.meta", checklist["meta"]), ("report.meta", report["meta"]), ("report.overview", report["overview"])):
        found += ["%s.%s is empty" % (name, key) for key, value in group.items() if value in (None, "", [])]
    found += ["report.architecture.%s is empty" % key for key in ("name", "rationale") if not report["architecture"].get(key)]
    found += ["report.%s is empty" % key for key in ("modules", "directoryTree", "roles") if not report[key]]
    if not checklist["preferences"]:
        found.append("checklist.preferences is empty")
    for name, there in moved_roles(report["roles"]):
        found.append("%s is there more than once (in %s): set report.roles without the old one" % (name, ", ".join(there)))
    for role in report["roles"]:
        name = role.get("name") or "a Role without a name"
        # A Role for one fixed file (README.md) has no naming rule to write down.
        fixed = role.get("layout") and not re.search(r"[*$]|capture", json.dumps(role["layout"]))
        required = [key for key in ("importance", "name", "layout", "naming", "group") if not (fixed and key == "naming")]
        if role.get("constraintOnly"):
            required = ["importance", "name", "note"]  # a rule on build files: gradle() says where they are
        found += ["%s has no %s" % (name, key) for key in required if not role.get(key)]
        for key in ("allowed", "forbidden"):
            loose = [rule for rule in role.get(key) or [] if not (isinstance(rule, dict) and rule.get("by"))]
            if loose:
                found.append("%s.%s: %d rules do not say how they are checked (by / how, 3-4)" % (name, key, len(loose)))
    if report["roles"] and not any(role.get("allowed") or role.get("forbidden") for role in report["roles"]):
        # A definition that only says where files go passed as a finished setup, with the rules of AGENTS.md unwritten.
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
SMALL = 150  # source files: up to here one agent reads the project and writes the definition in one pass
KOTEST_STYLES = ("Fun", "String", "Should", "Describe", "Behavior", "Word", "Free", "Feature", "Expect", "Annotation")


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


def source_count(files):
    return sum(1 for name in files if name.endswith((".kt", ".java", ".kts", ".groovy")) and not name.endswith(".gradle.kts"))


def start(language, module):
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
            sources = source_count(tracked_files(pathlib.Path.cwd(), output_of("git", "rev-parse", "--show-toplevel")))
            print("%s is there already: an earlier setup stopped here. Nothing was changed. Go on from it, do not start over" % there.as_posix())
            if sources <= SMALL:
                # The ids of the open items are the names of the step pages: listing them here sent a small model
                # to those pages, 65 KB more than the one page it needs.
                print("source files: %d -> read references/setup/small-project.md and no step page: the %d items that are not done "
                      "are the work of its sections, from its paragraph on a setup that stopped half way" % (sources, len(open_items)))
            else:
                print("not done: %s (`%s left` says what each one is)" % (" ".join(open_items) or "nothing", there.as_posix()))
                print("source files: %d -> references/setup/README.md, from its paragraph on a setup that stopped half way" % sources)
            return
    version = output_of("katachi", "--version")
    if version is None:
        raise Problem("the katachi command is not there or does not run: read references/setup/without-the-katachi-command.md")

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
    save(page, html, data)

    sources = source_count(files)
    print("made %s/check-list.html (0-1 and 0-2 are done, preferences hold the recommended values)" % workdir)
    print("\n".join(line for line in (doctor.stdout + doctor.stderr).splitlines() if not line.startswith("Picked up")).strip())
    if not kotlin:
        print("doctor found no Kotlin version: pass --kotlin <version> to scaffold")
    if not git:
        print("not a git repository: the changes cannot be undone, so tell the user to back up first")
    loose = output_of("git", "ls-files", "--others", "--exclude-standard", "--directory", "--no-empty-directory") if git else None
    if loose:
        print("not tracked and not ignored, so the check sees them too:\n  " + loose.replace("\n", "\n  "))
    print("source files: %d -> %s" % (sources, "references/setup/small-project.md" if sources <= SMALL else "the table in references/setup/README.md, from 1-1 on"))
    print("tracked files: %d" % len(files))
    if sources <= SMALL and len(files) <= 3 * SMALL:
        print("\n".join(files))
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
        naming = pathlib.PurePosixPath(paths[0]).name.rsplit(".", 1)[0] if paths and re.search(r"[*?]", paths[0]) else None
        found.append({
            "importance": importance.get(role["name"], 3), "name": role["name"], "group": ".".join(groups) or "(root)",
            "layout": ", ".join(paths), "naming": naming, "count": sum(line.get("matchedCount") or 0 for line in files),
        })
    return found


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


def main(arguments):
    asked = any(argument in ("-h", "--help") for argument in arguments[:2])
    if asked or len(arguments) < 2:
        print(__doc__.strip())
        return 0 if asked else 2
    if arguments[0] == "start":
        return start(arguments[1], arguments[2] if len(arguments) > 2 else "architecture-test")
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
        wrong = [word for word in rest if not re.fullmatch(r"[^=]+=[1-5]", word)]
        if wrong:
            raise Problem("the importance of a Role is written Name=1 to Name=5, not %s" % ", ".join(wrong))
        chosen = {name: int(number) for name, number in (word.split("=") for word in rest)}
        gone = with_roles(data["report"], roles_of(data, chosen), chosen)
        print("%d Roles, as name=importance (group): %s" % (len(data["report"]["roles"]), ", ".join(
            "%s=%s (%s)" % (role["name"], role.get("importance"), role.get("group")) for role in data["report"]["roles"]
        )))
        if gone:
            print("taken out, the definition has no such Role: %s" % ", ".join(str(name) for name in gone))
    elif command in ("done", "undone") and rest:
        known = {item["id"]: item for _, item in items(data)}
        if command == "done" and rest == ["all"]:
            rest = [item["id"] for step, item in items(data) if not step.get("optional")]
            # Said by the script because a small model took the marks back one by one: the items read
            # like work it had not done (a run with an empty definition, a log kept before a refactoring).
            print("every item is marked, also the ones worded for the long route (a run with an empty definition, "
                  "a log kept before a refactoring): the sections of the one-page setup are their work. Leave the marks.")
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
