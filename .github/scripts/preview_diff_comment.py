#!/usr/bin/env python3
"""Puts what verifyPreview found different from the base on the branch's pull request.

verifyPreview (katachi-intellij-plugin) renders the base commit in a git worktree and compares;
it writes the before/after report under katachi-intellij-plugin/build/preview/report:

  summary.md        the list (also the job summary)
  base/<png>        the base's picture, for a changed or missing PNG
  actual/<png>      this commit's picture, for a changed or new PNG
  diff/<png>        where a changed PNG differs, in red
  base-sha.txt      the base commit (the workflow copies it in from build/preview-base)

This script pushes those pictures to the branch `preview-diff-assets` (one commit per run, under
<pr>/<sha>/) and posts one comment on the open pull request of the branch, a table of
PNG | base | diff | actual with the pictures from that commit. Run again, it edits the same comment
(found by its marker). When nothing differs, it edits an earlier comment to say so and posts none.

Usage, from the repository root, in GitHub Actions (needs GH_TOKEN with contents: write and
pull-requests: write, and the checkout's credentials for git push):

  python3 .github/scripts/preview_diff_comment.py <owner/repo> <branch> <head sha> <run url>
"""
import json
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

MARKER = "<!-- katachi-preview-diff -->"
REPORT = Path("katachi-intellij-plugin/build/preview/report")
BASE_SHA_FILE = REPORT / "base-sha.txt"
ASSETS_BRANCH = "preview-diff-assets"
ASSETS_REF = f"refs/remotes/origin/{ASSETS_BRANCH}"
# The rows with pictures; the rest are listed by name, so the comment stays under GitHub's limit.
MAX_ROWS = 30
IMAGE_WIDTH = 220


def changes(report: Path) -> list[tuple[str, str]]:
    """(name, status) of every differing PNG, in the order of the report: changed, new, missing."""
    found = []
    for name in sorted(p.name for p in (report / "diff").glob("*.png")):
        found.append((name, "changed"))
    actual = {p.name for p in (report / "actual").glob("*.png")}
    base = {p.name for p in (report / "base").glob("*.png")}
    changed = {n for n, _ in found}
    found += [(n, "new") for n in sorted(actual - base - changed)]
    found += [(n, "missing") for n in sorted(base - actual - changed)]
    return found


def comment_body(rows: list[tuple[str, str]], image_url, head_sha: str, base_sha: str | None, run_url: str) -> str:
    """The Markdown of the comment. image_url(kind, name) gives a picture's URL."""
    against = f"base `{base_sha[:10]}`" if base_sha else "the base"
    lines = [MARKER, "## 🖼️ IDE plugin preview: differences from the base", ""]
    if not rows:
        lines.append(f"`{head_sha[:10]}` draws every preview PNG the same as {against}.")
        return "\n".join(lines) + "\n"
    lines += [
        f"`{head_sha[:10]}` against {against}: **{len(rows)}** PNGs differ. "
        f"The red in diff is where they do. Report: the `preview-diff` artifact of [the run]({run_url}).",
        "",
        "| PNG | base | diff | actual |",
        "|---|---|---|---|",
    ]

    def cell(kind: str, name: str, present: bool) -> str:
        return f'<img src="{image_url(kind, name)}" width="{IMAGE_WIDTH}">' if present else "—"

    for name, status in rows[:MAX_ROWS]:
        lines.append(
            f"| `{name}`<br>{status} "
            f"| {cell('base', name, status != 'new')} "
            f"| {cell('diff', name, status == 'changed')} "
            f"| {cell('actual', name, status != 'missing')} |"
        )
    rest = rows[MAX_ROWS:]
    if rest:
        lines += ["", f"<details><summary>{len(rest)} more</summary>", ""]
        lines += [f"- `{name}` ({status})" for name, status in rest]
        lines += ["", "</details>"]
    return "\n".join(lines) + "\n"


def run(*args: str, cwd: Path | None = None, check: bool = True) -> str:
    done = subprocess.run(args, cwd=cwd, text=True, capture_output=True)
    if check and done.returncode != 0:
        sys.exit(f"failed ({done.returncode}): {' '.join(args)}\n{done.stderr.strip()}")
    return done.stdout.strip()


def gh_json(*args: str):
    out = run("gh", "api", *args)
    return json.loads(out) if out else None


def push_pictures(report: Path, folder: str) -> str:
    """Commits report's base/, diff/ and actual/ under folder on ASSETS_BRANCH. Returns the commit's SHA."""
    for attempt in range(3):
        work = Path(tempfile.mkdtemp())
        try:
            exists = run("git", "ls-remote", "--heads", "origin", ASSETS_BRANCH) != ""
            run("git", "worktree", "add", "--detach", str(work))
            if exists:
                # Into a ref of its own: FETCH_HEAD belongs to the worktree it was fetched in.
                run("git", "fetch", "--depth=1", "origin", f"+refs/heads/{ASSETS_BRANCH}:{ASSETS_REF}")
                run("git", "checkout", "--detach", ASSETS_REF, cwd=work)
            else:
                run("git", "checkout", "--orphan", ASSETS_BRANCH, cwd=work)
            # Only this run's pictures in the tree; earlier runs' stay in the history their comments point at.
            run("git", "rm", "-rfq", "--ignore-unmatch", ".", cwd=work)
            for kind in ("base", "diff", "actual"):
                if (report / kind).is_dir():
                    shutil.copytree(report / kind, work / folder / kind)
            run("git", "add", "-A", cwd=work)
            run(
                "git", "-c", "user.name=github-actions[bot]",
                "-c", "user.email=41898282+github-actions[bot]@users.noreply.github.com",
                "commit", "-qm", f"preview diff {folder}", cwd=work,
            )
            pushed = subprocess.run(["git", "push", "origin", f"HEAD:refs/heads/{ASSETS_BRANCH}"], cwd=work)
            if pushed.returncode == 0:
                return run("git", "rev-parse", "HEAD", cwd=work)
            print(f"push to {ASSETS_BRANCH} was refused (attempt {attempt + 1}); retrying on its new tip")
        finally:
            run("git", "worktree", "remove", "--force", str(work), check=False)
            shutil.rmtree(work, ignore_errors=True)
    sys.exit(f"could not push to {ASSETS_BRANCH}")


def main() -> None:
    repo, branch, head_sha, run_url = sys.argv[1:5]
    owner = repo.split("/")[0]
    pulls = gh_json(f"repos/{repo}/pulls?head={owner}:{branch}&state=open&per_page=1") or []
    if not pulls:
        print(f"no open pull request for {branch}; nothing to comment on")
        return
    number = pulls[0]["number"]

    if not (REPORT / "summary.md").is_file() and os.environ.get("IDE_PLUGIN_RESULT", "success") != "success":
        print("the check failed before verifyPreview reported; nothing to say about the preview")
        return
    rows = changes(REPORT) if (REPORT / "summary.md").is_file() else []
    base_sha = BASE_SHA_FILE.read_text().strip() if BASE_SHA_FILE.is_file() else None

    comments = []
    page = 1
    while True:
        batch = gh_json(f"repos/{repo}/issues/{number}/comments?per_page=100&page={page}") or []
        comments += batch
        if len(batch) < 100:
            break
        page += 1
    earlier = next((c for c in comments if c["body"].startswith(MARKER)), None)

    if not rows and earlier is None:
        print("verifyPreview found no difference, and there is no earlier comment to update")
        return

    folder = f"{number}/{head_sha[:12]}"
    assets_sha = push_pictures(REPORT, folder) if rows else ""

    def image_url(kind: str, name: str) -> str:
        return f"https://github.com/{repo}/raw/{assets_sha[:12]}/{folder}/{kind}/{name}"

    body = comment_body(rows, image_url, head_sha, base_sha, run_url)
    if earlier:
        run("gh", "api", "-X", "PATCH", f"repos/{repo}/issues/comments/{earlier['id']}", "-f", f"body={body}")
        print(f"updated the comment on #{number}")
    else:
        run("gh", "api", "-X", "POST", f"repos/{repo}/issues/{number}/comments", "-f", f"body={body}")
        print(f"commented on #{number}")


if __name__ == "__main__":
    main()
