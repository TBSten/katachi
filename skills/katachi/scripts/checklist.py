#!/usr/bin/env python3
"""Read and write the two JSON blocks (checklist, report) of the setup's check-list.html.

  checklist.py FILE show [PATH]        print a block or one value of it (no PATH: what is filled in, in short)
  checklist.py FILE example [PATH]     print a filled-in example of a block (to see the keys and their types)
  checklist.py FILE merge < JSON       add to it: {"checklist": {...}, "report": {...}} on stdin
  checklist.py FILE set PATH < JSON    replace one value with the JSON on stdin (to remove an entry, say)
  checklist.py FILE done ID...         mark items done (0-1 0-2 ...)
  checklist.py FILE undone ID...       take the mark back
  checklist.py FILE warn STEP [TEXT]   put a warning on a step; without TEXT, clear it
  checklist.py FILE left               list what is not filled in or not done yet (the review of step 5)

PATH starts with the block: checklist.meta, report.roles, report.roles[name=ViewModel].forbidden

merge: objects are merged key by key. A list of objects gains the new entries, and an entry whose
id / name and group / path / role / violation and location is already there is updated in place.
Any other value is replaced. Only the two blocks change; the rest of the file stays byte for byte.
"""
import json
import re
import select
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
        found += ["%s has no %s" % (name, key) for key in required if not role.get(key)]
        for key in ("allowed", "forbidden"):
            loose = [rule for rule in role.get(key) or [] if not (isinstance(rule, dict) and rule.get("by"))]
            if loose:
                found.append("%s.%s: %d rules do not say how they are checked (by / how, 3-4)" % (name, key, len(loose)))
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


def main(arguments):
    asked = any(argument in ("-h", "--help") for argument in arguments[:2])
    if asked or len(arguments) < 2:
        print(__doc__.strip())
        return 0 if asked else 2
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
    elif command in ("done", "undone") and rest:
        known = {item["id"]: item for _, item in items(data)}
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
