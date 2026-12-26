#!/usr/bin/env python3
"""prerelease の骨組み。全手順を、順序・待ち・排他・完了の条件つきで確実に通す（KATACHI-581）。

SKILL.md の手順を人（AI）の記憶でなく、`workflow_steps.py` の一覧と状態ファイルで進める。
判断のいらない所（script）は `run` が走らせ、判断が要る所（サンプルの出来・画面の見え方など）だけ `brief` で AI に渡す。
どの手順も、`done` / `record` / `skip` のどれかで終わらせない限り、`report` は通らない（飛ばせない）。

状態ファイル: <release-dir>/tmp/workflow/state.json（ログ・依頼書は同じ場所）。

使い方（リポジトリの直下で。<id> は 1・3・6-1・10-2 など）:
  workflow.py start [--force] [--offline] [--base v0.4.0]   作業場所を作り（prepare.py）、状態ファイルを作る。STOP なら 1 で終わる
  workflow.py status [--json]                                手順ごとの状態、チェックリストの未記入、次にやること
  workflow.py next                                           いま始められるものだけ（script・AI・Mac に預けるもの・待ち）
  workflow.py run <id>... | --scripts [--ignore-deps]        script を走らせる。--scripts は始められる script を全部、排他を守って
  workflow.py brief <id>                                     AI に渡す依頼書（読むもの・材料・書く場所・判断すること）を出す
  workflow.py done <id> [--note ...]                         AI の仕事が終わった印。成果物の形を検査する
  workflow.py record <id> --status done|failed [--artifact <path>] --note ...   別の機械（Mac）の結果を写す
  workflow.py skip <id> --reason ...                         飛ばす（理由が必須。チェックリストの該当欄に理由を書く）
  workflow.py handoff                                        Mac で回す手順の依頼書（tmp/workflow/handoff-mac.md）
  workflow.py report --summary "<リリースノートの要約>"      全手順が終わっていれば、7 の報告を決まった形で出す
  workflow.py stop                                           背景の配信を止める
  workflow.py lint                                           手順の一覧と SKILL.md・チェックリスト・script の食い違いを出す（CI でも走る）

終了コード: 0 は成功、1 は手順の失敗・条件を満たさない、2 は使い方の誤り。標準ライブラリだけ。
"""
import argparse, concurrent.futures, contextlib, glob, json, os, platform, re, signal, subprocess, sys, threading, time, urllib.request
from datetime import datetime
from pathlib import Path

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from workflow_steps import STEPS, Cmd  # noqa: E402

SKILL_DIR = HERE.parent
TERMINAL = ("done", "failed", "skipped")
WARN_HEADING = re.compile(r"^### \[WARN / priority (\d+)/10\] (.+?)\s*$")
WARN_LIKE = re.compile(r"^#{2,4}\s*\[WARN\b")
ACKED = "decisions-acked"


# ───────────────────────── 場所・状態 ─────────────────────────

def repo_root():
    out = subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True, check=True)
    return Path(out.stdout.strip())


def current_version(root):
    m = re.search(r'^katachi\s*=\s*"([^"]+)"', (root / "gradle/libs.versions.toml").read_text(encoding="utf-8"), re.M)
    if not m:
        sys.exit("gradle/libs.versions.toml に katachi = \"...\" が見つかりません")
    return m.group(1)


def machine():
    """この機械が mac か cloud か。KATACHI_PRERELEASE_WHERE で上書きできる（テスト・RC 用）。"""
    forced = os.environ.get("KATACHI_PRERELEASE_WHERE")
    if forced in ("mac", "cloud"):
        return forced
    return "mac" if platform.system() == "Darwin" else "cloud"


def now():
    return datetime.now().astimezone().isoformat(timespec="seconds")


_THREAD_LOCK = threading.RLock()


class Ctx:
    """1 回の実行の入れ物。steps を差し替えられる（テスト用）。"""

    def __init__(self, root, release_dir, steps=STEPS, where=None):
        self.root = Path(root)
        self.rd = Path(release_dir)
        self.steps = tuple(steps)
        self.by_id = {s.id: s for s in self.steps}
        self.where = where or machine()
        self.work = self.rd / "tmp" / "workflow"
        self.state_path = self.work / "state.json"

    def load(self):
        if not self.state_path.exists():
            sys.exit(f"状態ファイルがありません: {self.state_path}\n先に `workflow.py start` を実行してください")
        return json.loads(self.state_path.read_text(encoding="utf-8"))

    def save(self, state):
        self.work.mkdir(parents=True, exist_ok=True)
        tmp = self.state_path.with_name(f"state.{os.getpid()}.{threading.get_ident()}.tmp")
        tmp.write_text(json.dumps(state, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        tmp.replace(self.state_path)

    @contextlib.contextmanager
    def locked(self):
        """状態ファイルの読み書きを、スレッド間・プロセス間で重ならないようにする（run --scripts と手の `done` が重なっても失わない）。"""
        self.work.mkdir(parents=True, exist_ok=True)
        with _THREAD_LOCK, open(self.work / "state.lock", "a") as lf:
            try:
                import fcntl
                fcntl.flock(lf, fcntl.LOCK_EX)
            except ImportError:  # Windows: スレッド間の排他だけ
                pass
            yield

    def update(self, sid, mine):
        """1 手順の状態だけを書き換える（読み直してから書く）。"""
        with self.locked():
            state = self.load()
            state["steps"][sid] = mine
            self.save(state)

    def sub(self, text, base=None):
        return (text.replace("{py}", sys.executable).replace("{scripts}", str(HERE)).replace("{repo}", str(self.root))
                .replace("{rd}", str(self.rd)).replace("{tmp}", str(self.rd / "tmp")).replace("{work}", str(self.work)))

    def argv(self, cmd, base):
        out = []
        for a in cmd.argv:
            if a == "{base_args}":
                out += ["--base", base] if base else []
            elif a == "{gradle_flags}":
                out += ["--no-daemon", "--console=plain", "--project-cache-dir",
                        str(self.root / ".local/tmp/gradle-cache/prerelease-ci")]
            else:
                out.append(self.sub(a))
        return out


def step_state(state, sid):
    return state["steps"].get(sid, {"status": "pending"})


def status_of(ctx, state, step):
    """保存された状態。Mac の手順をクラウドで見たときは、記録が無ければ handoff（預ける）。"""
    st = step_state(state, step.id)["status"]
    if st == "pending" and step.where == "mac" and ctx.where != "mac":
        return "handoff"
    return st


# ───────────────────────── 順序・待ち ─────────────────────────

def unmet_needs(ctx, state, step):
    return [n for n in step.needs if status_of(ctx, state, ctx.by_id[n]) != "done"]


def blockers(ctx, state, step, ignore_deps=False):
    """始められない理由の一覧（空なら始められる）。"""
    if ignore_deps:
        return []
    why = []
    for n in step.needs:
        if status_of(ctx, state, ctx.by_id[n]) != "done":
            why.append(f"{n} が done になるのを待つ")
    for a in step.after:
        if status_of(ctx, state, ctx.by_id[a]) not in TERMINAL + ("handoff",):
            why.append(f"{a} が終わるのを待つ")
    return why


def gradle_busy():
    try:
        return subprocess.run(["pgrep", "-f", "GradleWrapperMain"], capture_output=True).returncode == 0
    except FileNotFoundError:
        return False


def find_cycle(steps):
    by = {s.id: s for s in steps}
    seen, stack = set(), []

    def visit(i):
        if i in stack:
            return stack[stack.index(i):] + [i]
        if i in seen:
            return None
        seen.add(i)
        stack.append(i)
        for d in by[i].needs + by[i].after:
            if d in by:
                c = visit(d)
                if c:
                    return c
        stack.pop()
        return None

    for s in steps:
        c = visit(s.id)
        if c:
            return c
    return None


def classify(ctx, state):
    """次にやることを 5 つに分ける。"""
    out = {"run": [], "brief": [], "handoff": [], "waiting": [], "judge": [], "running": []}
    for s in ctx.steps:
        st = status_of(ctx, state, s)
        if st == "running":
            out["running"].append(s)
        elif st == "ran":
            out["judge"].append(s)
        elif st == "handoff":
            out["handoff"].append(s)
        elif st == "pending":
            why = blockers(ctx, state, s)
            if why:
                out["waiting"].append((s, why))
            elif s.kind in ("script", "hybrid"):
                out["run"].append(s)
            else:
                out["brief"].append(s)
    return out


def stale_steps(ctx, state):
    out = []
    for s in ctx.steps:
        mine = step_state(state, s.id)
        if mine.get("status") not in ("ran", "done") or not s.refresh_after:
            continue
        for r in s.refresh_after:
            theirs = step_state(state, r)
            if theirs.get("status") in ("done", "failed") and (theirs.get("finished_ts") or 0, theirs.get("finished", "")) > (mine.get("finished_ts") or 0, mine.get("finished", "")):
                out.append((s, r))
    return out


# ───────────────────────── 走らせる ─────────────────────────

def run_cmd(ctx, state, step, cmd, base, log):
    """Cmd を 1 つ走らせる。通ったら True。"""
    argv = ctx.argv(cmd, base)
    cwd = ctx.sub(cmd.cwd) if cmd.cwd else str(ctx.root)
    log.write(f"\n$ {' '.join(argv)}   (cwd={cwd})\n")
    log.flush()
    if cmd.detach:
        pidfile = ctx.work / "serve.pid"
        proc = subprocess.Popen(argv, cwd=cwd, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        pidfile.write_text(str(proc.pid))
        deadline = time.time() + 90
        while time.time() < deadline:
            if proc.poll() is not None:
                log.write(f"配信が起動できずに終わった（終了コード {proc.returncode}）\n")
                return False
            try:
                urllib.request.urlopen(cmd.ready_url, timeout=3).read(1)
                log.write(f"配信が答えた: {cmd.ready_url}（pid {proc.pid}）\n")
                return True
            except Exception:  # noqa: BLE001 まだ起動していない
                time.sleep(1)
        log.write(f"配信が 90 秒たっても答えない: {cmd.ready_url}\n")
        stop_serve(ctx)
        return False
    out = open(ctx.sub(cmd.stdout_to), "w", encoding="utf-8") if cmd.stdout_to else None
    try:
        proc = subprocess.run(argv, cwd=cwd, stdout=out or log, stderr=subprocess.STDOUT if not out else log, text=True)
    except FileNotFoundError as e:
        log.write(f"コマンドが見つかりません: {e}\n")
        return False
    finally:
        if out:
            out.close()
    log.write(f"→ 終了コード {proc.returncode}\n")
    return proc.returncode in cmd.ok_codes


def execute(ctx, sid, base, ignore_deps=False, quiet=False):
    """script・hybrid の手順を 1 つ走らせて、状態に書く。通れば True。"""
    step = ctx.by_id[sid]
    state = ctx.load()
    if step.kind == "ai" or not step.cmds:
        sys.exit(f"{sid} は走らせる script がありません（種別 {step.kind}）。`brief` → `done`")
    if step.where == "mac" and ctx.where != "mac" and not ignore_deps:
        sys.exit(f"{sid} は Mac で回す手順です。`workflow.py handoff` で依頼書を作ってください（Mac では `run {sid} --ignore-deps`）")
    why = blockers(ctx, state, step, ignore_deps)
    if why:
        sys.exit(f"{sid} はまだ始められません: " + " / ".join(why) + "（待たずに走らせるなら --ignore-deps）")
    if "gradle" in step.locks and gradle_busy():
        sys.exit(f"{sid}: ほかの Gradle が走っています（pgrep -f GradleWrapperMain）。終わってからもう一度")
    ctx.work.mkdir(parents=True, exist_ok=True)
    (ctx.rd / "tmp").mkdir(parents=True, exist_ok=True)
    started = now()
    ctx.update(sid, {"status": "running", "started": started})
    ok = True
    t0 = time.time()
    with open(ctx.work / f"{sid}.log", "w", encoding="utf-8") as log:
        for cmd in step.cmds:
            if not run_cmd(ctx, state, step, cmd, base, log):
                ok = False
                if cmd.stop_on_fail:
                    break
    state = ctx.load()
    mine = {"started": started, "finished": now(), "finished_ts": time.time(), "seconds": round(time.time() - t0),
            "log": str(ctx.work / f"{sid}.log")}
    why = ""
    if ok and step.kind == "script" and step.artifact:
        # script が書いた成果物も、AI の成果物と同じ形の検査にかける（警告の見出し・{TODO}・空）
        problems, warns = check_artifact(ctx, state, step)
        mine["warns"] = warns
        if problems:
            ok, why = False, "成果物が形に合わない: " + " / ".join(problems)
    if ok:
        mine["status"] = "done" if step.kind == "script" else "ran"
    else:
        mine["status"] = "failed"
        mine["note"] = why or ("script が落ちた" + ("（priority %d の警告）" % step.fail_priority if step.fail_priority else "（材料が出なかった。ログを見て、直して再実行するか skip）"))
    ctx.update(sid, mine)
    if not quiet:
        print(f"{'✅' if ok else '❌'} {sid} {step.title}: {mine['status']}（{mine['seconds']} 秒、ログ {mine['log']}）")
    return ok


def run_all_scripts(ctx, base):
    """始められる script・hybrid を、Gradle を 1 つだけにして全部走らせる。"""
    failed = []
    while True:
        state = ctx.load()
        ready = classify(ctx, state)["run"]
        if not ready:
            break
        locked = [s for s in ready if s.locks]
        batch = [s for s in ready if not s.locks]
        if locked:
            batch.append(locked[0])
        with concurrent.futures.ThreadPoolExecutor(max_workers=len(batch)) as pool:
            futs = {pool.submit(execute, ctx, s.id, base, False, True): s for s in batch}
            for f, s in futs.items():
                try:
                    ok = f.result()
                except SystemExit as e:
                    print(f"⏸ {s.id}: {e}")
                    ok = None
                st = step_state(ctx.load(), s.id)["status"]
                print(f"{'✅' if st in ('done', 'ran') else '❌' if st == 'failed' else '⏸'} {s.id} {s.title}: {st}")
                if st == "failed":
                    failed.append(s.id)
                if ok is None:
                    return failed  # 続けると同じものを選び続ける
    return failed


def stop_serve(ctx):
    pidfile = ctx.work / "serve.pid"
    if not pidfile.exists():
        return False
    try:
        os.killpg(int(pidfile.read_text()), signal.SIGTERM)
    except (ProcessLookupError, ValueError, PermissionError):
        pass
    pidfile.unlink(missing_ok=True)
    return True


# ───────────────────────── 成果物・チェックリスト ─────────────────────────

def artifact_files(ctx, step):
    if not step.artifact:
        return []
    return [Path(p) for p in sorted(glob.glob(str(ctx.rd / step.artifact)))]


def parse_warns(text):
    """`### [WARN / priority N/10] タイトル` を拾う。形の崩れた見出しは (None, 行) で返す。"""
    out = []
    for line in text.splitlines():
        m = WARN_HEADING.match(line)
        if m:
            out.append((int(m.group(1)), m.group(2)))
        elif WARN_LIKE.match(line):
            out.append((None, line.strip()))
    return out


def check_artifact(ctx, state, step):
    """done にしてよいかの検査。問題の一覧を返す（空なら通る）。"""
    problems, warns = [], []
    if not step.artifact:
        return problems, warns
    files = artifact_files(ctx, step)
    if not files:
        return [f"成果物がありません: {ctx.rd / step.artifact}"], warns
    ran = step_state(state, step.id).get("finished_ts")
    for f in files:
        text = f.read_text(encoding="utf-8", errors="replace")
        if len(text.strip()) < 40:
            problems.append(f"{f.name} がほぼ空です")
        if "{TODO" in text:
            problems.append(f"{f.name} に {{TODO}} が残っています")
        for pri, title in parse_warns(text):
            if pri is None:
                problems.append(f"{f.name}: 警告の見出しが形に合いません（`### [WARN / priority N/10] タイトル`）: {title}")
            else:
                warns.append({"priority": pri, "title": title, "file": f.name})
        if step.touched_after_material and ran and f.stat().st_mtime <= ran:
            problems.append(f"{f.name} は材料を作ったあとに書き換えられていません（判断が書かれていない）")
    return problems, warns


def sections(text):
    """prerelease-check-list.md を `## <番号>. ` の節に分ける。{番号: 本文}。番号の無い節は名前で。"""
    out, key, buf = {}, None, []
    for line in text.splitlines():
        m = re.match(r"^## (\d+)\.", line)
        if m or line.startswith("## "):
            if key is not None:
                out[key] = "\n".join(buf)
            key, buf = (m.group(1) if m else line[3:].strip()), []
        elif key is not None:
            buf.append(line)
    if key is not None:
        out[key] = "\n".join(buf)
    return out


def checklist_todos(ctx, state):
    """記入が残っている行 {節: [行]}。丸ごと飛ばした節と、飛ばした手順の行は数えない。"""
    path = ctx.rd / "prerelease-check-list.md"
    if not path.exists():
        return {"(チェックリスト)": [f"{path} がありません"]}
    secs = sections(path.read_text(encoding="utf-8"))
    skipped = {s.id for s in ctx.steps if step_state(state, s.id)["status"] == "skipped"}
    out = {}
    for num, body in secs.items():
        members = [s for s in ctx.steps if s.checklist == num]
        if members and all(m.id in skipped for m in members):
            continue
        lines = []
        for line in body.splitlines():
            if "{TODO" not in line:
                continue
            m = re.match(r"^- \[.\] (\d+(?:-\d+)?)\b", line)
            if m and m.group(1) in skipped:
                continue
            lines.append(line.strip())
        if lines:
            out[num] = lines
    return out


def todos_for(ctx, state, step):
    """その手順の記入欄で、まだ {TODO} が残っている行（節を共有していれば、`- [ ] <id> …` の行だけ）。"""
    lines = checklist_todos(ctx, state).get(step.checklist, []) if step.checklist else []
    if len([s for s in ctx.steps if s.checklist == step.checklist]) > 1:
        lines = [l for l in lines if re.match(rf"^- \[.\] {re.escape(step.id)}\b", l)]
    return lines


def rewrite_skipped_lines(ctx, step, reason):
    """飛ばした手順の欄に理由を書く。節がその手順だけなら、未記入の行を 1 行にまとめる。
    節が手順の共有（9・10 など）なら、`- [ ] <id> …` で始まる行だけを書き換える。"""
    path = ctx.rd / "prerelease-check-list.md"
    if not path.exists() or not step.checklist:
        return
    sole = len([s for s in ctx.steps if s.checklist == step.checklist]) == 1
    out, in_sec, wrote = [], False, False
    for line in path.read_text(encoding="utf-8").split("\n"):
        m = re.match(r"^## (\d+)\.", line)
        if line.startswith("## "):
            in_sec, wrote = bool(m and m.group(1) == step.checklist), False
        if in_sec and "{TODO" in line:
            lm = re.match(r"^- \[.\] (\d+(?:-\d+)?)\b", line)
            if lm and lm.group(1) == step.id:
                line = f"- [x] {step.id} ⏭ スキップ: {reason}"
            elif sole:
                if wrote:
                    continue
                wrote = True
                line = f"- [x] {step.id} ⏭ スキップ: {reason}" if line.lstrip().startswith("- ") else f"    ⏭ スキップ: {reason}"
        out.append(line)
    path.write_text("\n".join(out), encoding="utf-8")


# ───────────────────────── 表示 ─────────────────────────

ICON = {"pending": "⬜", "running": "🔄", "ran": "🟨", "done": "✅", "failed": "❌", "skipped": "⏭", "handoff": "📦"}
LABEL = {"pending": "未着手", "running": "実行中", "ran": "材料済（AI の判断待ち）", "done": "完了", "failed": "失敗",
         "skipped": "スキップ", "handoff": "Mac に預ける"}


def print_status(ctx, state):
    todos = checklist_todos(ctx, state)
    print(f"作業場所: {ctx.rd}   基準: {state.get('base') or '（各 script の既定: 最新のタグ）'}   この機械: {ctx.where}")
    print()
    for s in ctx.steps:
        st = status_of(ctx, state, s)
        mine = step_state(state, s.id)
        extra = []
        if mine.get("seconds"):
            extra.append(f"{mine['seconds']} 秒")
        if mine.get("note"):
            extra.append(mine["note"])
        if mine.get("reason"):
            extra.append("理由: " + mine["reason"])
        if s.checklist and st in ("done", "failed") and s.checklist in todos and s.id == [m for m in ctx.steps if m.checklist == s.checklist][-1].id:
            extra.append(f"チェックリスト {s.checklist} の未記入 {len(todos[s.checklist])} 行")
        print(f"{ICON.get(st, '?')} {s.id:<5} {s.title}  [{s.kind}{'・Mac' if s.where == 'mac' else ''}] {LABEL.get(st, st)}" + (f"  — {' / '.join(extra)}" if extra else ""))
    for s, r in stale_steps(ctx, state):
        print(f"⚠️ {s.id} の材料は {r} より前のもの。{r} のあとでもう一度 `run {s.id}`")
    nxt = classify(ctx, state)
    print()
    print_next(nxt)


def print_next(nxt):
    if nxt["run"]:
        print("▶ script を走らせる:  workflow.py run " + " ".join(s.id for s in nxt["run"]) + "   （または run --scripts）")
    if nxt["judge"]:
        print("🧠 AI の判断待ち（材料は出ている）: " + " ".join(s.id for s in nxt["judge"]) + "   → workflow.py brief <id>、終わったら done <id>")
    if nxt["brief"]:
        print("🧠 AI に渡す:         " + " ".join(s.id for s in nxt["brief"]) + "   → workflow.py brief <id>、終わったら done <id>")
    if nxt["handoff"]:
        print("📦 Mac で回す:        " + " ".join(s.id for s in nxt["handoff"]) + "   → workflow.py handoff")
    for s, why in nxt["waiting"]:
        print(f"⏳ {s.id}: {' / '.join(why)}")
    if nxt["running"]:
        print("🔄 実行中（落ちて止まったままなら、もう一度 `run <id>`）: " + " ".join(s.id for s in nxt["running"]))
    if not any(nxt[k] for k in ("run", "judge", "brief", "handoff", "running")) and not nxt["waiting"]:
        print("全部の手順が終わっています。→ workflow.py report --summary \"…\"")


def decisions_for(step):
    return ("README.md",) + tuple(step.decisions)


def make_brief(ctx, state, step):
    sk = SKILL_DIR
    rel = lambda p: str(Path(p).relative_to(ctx.root)) if str(p).startswith(str(ctx.root)) else str(p)  # noqa: E731
    lines = [f"# 手順 {step.id}: {step.title}", "", f"- 種別: {step.kind}（{'Mac' if step.where == 'mac' else 'クラウドでも Mac でも'}）",
             f"- 作業場所: {ctx.rd}（成果物は直下、ログ・材料・下書きは tmp/ の下）"]
    if step.model:
        lines += [f"- subagent に任せるときのモデル: {step.model}"]
    lines += ["", "## 読むもの", f"- {rel(sk / 'SKILL.md')} の、手順 {step.id.split('-')[0]} の節"]
    lines += [f"- {rel(sk / 'references' / r)}" for r in step.refs]
    lines += [f"- {rel(sk / 'decisions' / d)}" for d in decisions_for(step)]
    lines += ["  - decisions/ は過去の判断。同じものは警告にせず「過去の判断どおり」に並べる（README の「照らし方」に従う）"]
    if step.skill:
        lines += [f"- 先に skill を呼ぶ: `{step.skill}`"]
    if step.material:
        p = ctx.rd / step.material
        lines += ["", "## 材料", f"- {p}（{'ある' if p.exists() else 'まだ無い → workflow.py run ' + step.id}）"]
    lines += ["", "## 判断すること", step.judge or "（SKILL.md の節のとおり）"]
    if step.parts:
        lines += ["", "## 並列に分ける（区分ごとに subagent）", "- " + " / ".join(step.parts),
                  f"- 下書きは {ctx.rd / 'tmp'}/ の下（part-*.md など）。成果物に統合するのはオーケストレータ"]
    if step.artifact:
        lines += ["", "## 書くもの", f"- {ctx.rd / step.artifact}" + ("（`*` はチャーターなどの単位ごとに 1 つ）" if "*" in step.artifact else "")]
    mine = checklist_lines(ctx, step)
    if mine:
        lines += ["", f"## チェックリスト（節 {step.checklist}）に書く欄（オーケストレータが埋める）"] + [f"- {m}" for m in mine]
    lines += ["", "## 警告の形（subagent の報告にも含めさせる）", "```md", "### [WARN / priority 10/10] {警告内容タイトル}", "", "{警告内容詳細}", "```",
              "- 成果物の中の警告見出しは上の形だけ（`done` が検査し、`report` が priority を集計する）",
              "", "## 終わったら", "1. 成果物を書く（`{TODO}` を残さない）",
              f"2. prerelease-check-list.md の節 {step.checklist or '（無し）'} を埋める",
              f"3. `python3 {rel(HERE / 'workflow.py')} done {step.id}`"]
    return "\n".join(lines) + "\n"


# ───────────────────────── コマンド ─────────────────────────

def cmd_start(ctx_factory, args):
    root = repo_root()
    rd = Path(args.release_dir) if args.release_dir else root / ".local" / f"release-v{current_version(root)}"
    ctx = Ctx(root, rd)
    prep = [sys.executable, str(HERE / "prepare.py")] + (["--force"] if args.force else []) + (["--offline"] if args.offline else [])
    r = subprocess.run(prep, cwd=root)
    if r.returncode != 0:
        print("\nSTOP: prepare.py が止まりました。利用者に確認し、続けるなら `workflow.py start --force`")
        return 1
    ctx.work.mkdir(parents=True, exist_ok=True)
    state = json.loads(ctx.state_path.read_text()) if ctx.state_path.exists() else {"steps": {}}
    state["version"] = current_version(root)
    state["base"] = args.base or state.get("base")
    state["started"] = state.get("started") or now()
    state["steps"]["1"] = {"status": "done", "started": now(), "finished": now(), "note": "prepare.py"}
    ctx.save(state)
    print(f"\n✅ 状態ファイルを作りました: {ctx.state_path}\n")
    print_status(ctx, state)
    return 0


def get_ctx(args):
    root = repo_root()
    rd = Path(args.release_dir) if getattr(args, "release_dir", None) else root / ".local" / f"release-v{current_version(root)}"
    return Ctx(root, rd)


def need_step(ctx, sid):
    if sid not in ctx.by_id:
        sys.exit(f"手順 {sid} はありません（{' '.join(ctx.by_id)}）")
    return ctx.by_id[sid]


def cmd_status(ctx, args):
    state = ctx.load()
    if args.json:
        print(json.dumps({"steps": {s.id: status_of(ctx, state, s) for s in ctx.steps},
                          "todo_sections": sorted(checklist_todos(ctx, state))}, ensure_ascii=False, indent=2))
    else:
        print_status(ctx, state)
    return 0


def cmd_next(ctx, args):
    print_next(classify(ctx, ctx.load()))
    return 0


def cmd_run(ctx, args):
    state = ctx.load()
    base = state.get("base")
    if args.scripts:
        failed = run_all_scripts(ctx, base)
        print()
        print_next(classify(ctx, ctx.load()))
        return 1 if failed else 0
    if not args.ids:
        sys.exit("手順の id か --scripts を指定してください")
    ok = True
    for sid in args.ids:
        need_step(ctx, sid)
        ok = execute(ctx, sid, base, args.ignore_deps) and ok
    return 0 if ok else 1


def cmd_brief(ctx, args):
    state = ctx.load()
    step = need_step(ctx, args.id)
    text = make_brief(ctx, state, step)
    out = ctx.work / "briefs" / f"{step.id}.md"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(text, encoding="utf-8")
    print(text)
    print(f"（依頼書: {out}）")
    return 0


def cmd_done(ctx, args):
    state = ctx.load()
    step = need_step(ctx, args.id)
    mine = step_state(state, step.id)
    if step.kind == "script":
        sys.exit(f"{step.id} は script の手順です。`run {step.id}` の結果で決まります（外で走らせたなら `record`）")
    if step.cmds and mine["status"] != "ran":
        sys.exit(f"{step.id}: 先に材料を作ってください（`run {step.id}`）。いまの状態: {mine['status']}")
    unmet = unmet_needs(ctx, state, step)
    if unmet and not getattr(args, "ignore_deps", False):
        sys.exit(f"{step.id}: 先に {' '.join(unmet)} を done にしてください（外で済ませたなら `record`、続けるなら --ignore-deps）")
    problems, warns = check_artifact(ctx, state, step)
    if not step.artifact:
        # 成果物の無い手順（2 の翻訳同期）は、チェックリストの記入が「やった」の証拠
        problems += [f"チェックリストの節 {step.checklist} が未記入: {l[:70]}" for l in todos_for(ctx, state, step)]
    if problems:
        print(f"❌ {step.id} はまだ done にできません:")
        for p in problems:
            print("  - " + p)
        return 1
    ctx.update(step.id, {**mine, "status": "done", "finished": now(), "finished_ts": time.time(), "warns": warns, "note": args.note or mine.get("note", "")})
    state = ctx.load()
    big = [w for w in warns if w["priority"] >= 7]
    print(f"✅ {step.id} {step.title}: done（警告 {len(warns)} 件・priority 7 以上 {len(big)} 件）")
    todo = checklist_todos(ctx, state)
    if step.checklist in todo:
        print(f"📝 チェックリストの節 {step.checklist} に未記入が {len(todo[step.checklist])} 行あります")
    return 0


def cmd_record(ctx, args):
    state = ctx.load()
    step = need_step(ctx, args.id)
    warns = []
    if args.artifact:
        src = Path(args.artifact)
        if not src.exists():
            sys.exit(f"成果物がありません: {src}")
        if step.artifact and "*" not in step.artifact:
            dst = ctx.rd / step.artifact
            if src.resolve() != dst.resolve():
                dst.write_text(src.read_text(encoding="utf-8"), encoding="utf-8")
    if step.artifact and artifact_files(ctx, step):
        _, warns = check_artifact(ctx, state, step)
    ctx.update(step.id, {"status": args.status, "finished": now(), "finished_ts": time.time(), "note": args.note, "recorded": True, "warns": warns})
    print(f"✅ {step.id} を {args.status} として記録しました（{args.note}）")
    return 0


def cmd_skip(ctx, args):
    state = ctx.load()
    step = need_step(ctx, args.id)
    if len(args.reason.strip()) < 4:
        sys.exit("--reason に飛ばす理由を書いてください")
    ctx.update(step.id, {"status": "skipped", "finished": now(), "finished_ts": time.time(), "reason": args.reason})
    rewrite_skipped_lines(ctx, step, args.reason)
    print(f"⏭ {step.id} を飛ばしました: {args.reason}（チェックリストの欄にも書きました）")
    return 0


def cmd_handoff(ctx, args):
    state = ctx.load()
    pend = [s for s in ctx.steps if s.where == "mac" and step_state(state, s.id)["status"] in ("pending", "failed")]
    if not pend:
        print("Mac に預ける手順はありません")
        return 0
    branch = subprocess.run(["git", "rev-parse", "--abbrev-ref", "HEAD"], cwd=ctx.root, capture_output=True, text=True).stdout.strip()
    sha = subprocess.run(["git", "rev-parse", "--short", "HEAD"], cwd=ctx.root, capture_output=True, text=True).stdout.strip()
    py = "python3 .claude/skills/prerelease/scripts/workflow.py"
    base = f" --base {state['base']}" if state.get("base") else ""
    lines = [f"# Mac で回す prerelease の手順（版 {state.get('version')}）", "",
             f"クラウド側のコミット: `{sha}`（ブランチ {branch}）。Mac の checkout を先に同期する（手元の変更は触らない・了承を取ってから）。", "",
             "```shell", "git fetch origin --tags", f"{py} start --offline{base}   # 作業場所を作る（STOP なら --force）"]
    run_ids = [s.id for s in pend if s.kind in ("script", "hybrid")]
    if run_ids:
        lines.append(f"{py} run {' '.join(run_ids)} --ignore-deps   # 順に 1 つずつ（Gradle・画面を重ねない）")
    lines += ["```", ""]
    for s in pend:
        lines += [f"## {s.id} {s.title}", f"- 成果物: `{ctx.rd.name}/{s.artifact}`" if s.artifact else "- 成果物: （チェックリストへ）"]
        if s.kind == "ai":
            lines += [f"- AI の仕事: `{py} brief {s.id}` の依頼書どおり。終わったら `{py} done {s.id} --ignore-deps`（Mac では先の手順の状態が無いため）"]
        if s.note:
            lines += [f"- 注意: {s.note}"]
        lines += [""]
    lines += ["## 結果をクラウドへ戻す", "各手順の成果物（`.md`）を貼り戻し、クラウド側で次を実行する:", "```shell",
              *[f"{py} record {s.id} --status done|failed --artifact <貼った .md の path> --note \"Mac で実行\"" for s in pend], "```", ""]
    out = ctx.work / "handoff-mac.md"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text("\n".join(lines), encoding="utf-8")
    print("\n".join(lines))
    print(f"（依頼書: {out}）")
    return 0


def collect_warnings(ctx, state):
    """(重要な警告, 軽微な警告の件数)。失敗した script は priority の警告として重要側へ。"""
    big, small = [], 0
    for s in ctx.steps:
        mine = step_state(state, s.id)
        if mine["status"] == "failed" and s.fail_priority:
            big.append({"priority": s.fail_priority, "title": f"{s.id} {s.title} が落ちた", "file": f"{s.id}.log"})
        for w in mine.get("warns", []):
            if w["priority"] >= 7:
                big.append(w)
            else:
                small += 1
    return sorted(big, key=lambda w: -w["priority"]), small


def judged_count(ctx):
    path = ctx.rd / "prerelease-check-list.md"
    if not path.exists():
        return 0
    return sum(int(n) for n in re.findall(r"過去の判断どおりで(?:出さなかった|要検討にしなかった): (\d+) 件", path.read_text(encoding="utf-8")))


def validate_summary(text):
    sentences = [x for x in re.split(r"(?<=。)", text.strip()) if x.strip()]
    if not 1 <= len(sentences) <= 5:
        return f"リリースノートの要約は 1〜5 文にしてください（いま {len(sentences)} 文。標準は 3 文）"
    for x in sentences:
        if len(x.strip()) > 100:
            return f"1 文が 100 字を超えています: {x.strip()[:30]}…"
    return None


def count_todo_items(ctx):
    p = ctx.rd / "TODO.html"
    return len(re.findall(r'<div class="item"[^>]*data-id=', p.read_text(encoding="utf-8"))) if p.exists() else 0


def checklist_lines(ctx, step):
    """チェックリストの、その手順の行（`- [ ] <id> …`。節に手順が 1 つだけならその節の箇条書き全部）。"""
    path = ctx.rd / "prerelease-check-list.md"
    if not path.exists() or not step.checklist:
        return []
    body = sections(path.read_text(encoding="utf-8")).get(step.checklist, "")
    items = [re.sub(r"^- \[.\] ", "", l).strip() for l in body.splitlines() if re.match(r"^- \[.\] ", l)]
    members = [m for m in ctx.steps if m.checklist == step.checklist]
    if len(members) == 1:
        return items
    return [i for i in items if re.match(rf"{re.escape(step.id)}\b", i)]


def build_index(ctx, state, summary, big, small):
    """index.html（結果をひとまとめにしたもの）を、状態とチェックリストから作る。templates/index.html の見た目をそのまま使う。"""
    import html
    esc = html.escape
    tpl = (SKILL_DIR / "templates" / "index.html").read_text(encoding="utf-8")
    head, rest = tpl.split("<main>", 1)
    tail = rest.split("</main>", 1)[1]
    sha = subprocess.run(["git", "rev-parse", "--short", "HEAD"], cwd=ctx.root, capture_output=True, text=True).stdout.strip()
    version = state.get("version", "?")
    cards = []
    for s in ctx.steps:
        mine, st = step_state(state, s.id), status_of(ctx, state, s)
        warns = mine.get("warns", [])
        p7 = [w for w in warns if w["priority"] >= 7]
        cls = "warn-c" if st == "failed" or p7 else "note-c" if warns or st in ("skipped", "handoff") else "ok-c"
        result = {"done": "完了", "failed": "失敗", "skipped": "スキップ（" + mine.get("reason", "") + "）", "handoff": "Mac に預けた（結果待ち）"}.get(st, LABEL.get(st, st))
        if warns:
            result += f"・警告 {len(warns)} 件（p7 以上 {len(p7)}）"
        links = [f'<a href="{esc(f.name)}">{esc(f.name)}</a>' for f in artifact_files(ctx, s)]
        det = "".join(f"<li>{esc(l)}</li>" for l in checklist_lines(ctx, s))
        cards.append(f'  <div class="card {cls}"><div class="n">{esc(s.id)}. {esc(s.title)}</div><div class="r">{esc(result)}</div>'
                     f'<div class="l">{" ・ ".join(links)}</div>' + (f"<details><summary>チェックリスト</summary><ul>{det}</ul></details>" if det else "") + "</div>")
    warn_html = "".join(f'<div class="item"><div></div><div class="t"><span class="p p{w["priority"]}">p{w["priority"]}</span>{esc(w["title"])}</div>'
                        f'<div class="body">{esc(w["file"])}</div></div>' for w in big)
    per = "".join(f"<li>{esc(s.id)}: {len([w for w in step_state(state, s.id).get('warns', []) if w['priority'] < 7])} 件</li>"
                  for s in ctx.steps if [w for w in step_state(state, s.id).get("warns", []) if w["priority"] < 7])
    n_todo = count_todo_items(ctx)
    body = f"""
<h1><span class="badge {'warn' if big else 'ok'}">{'⚠️' if big else '✅'}</span>v{esc(version)} リリース前チェック</h1>
<p class="sub">{datetime.now().strftime('%Y-%m-%d %H:%M')} / 対象 {esc(sha)} / 基準 {esc(state.get('base') or '最新のタグ')}</p>
<div class="lead"><div>{esc(summary.strip())}</div>
  <p class="sub" style="margin:8px 0 0"><a href="TODO.html">TODO（{n_todo} 件）</a> ・ <a href="release-note.md">リリースノート</a> ・ <a href="prerelease-check-list.md">チェックリスト</a></p></div>
""" + (f'<h2 style="--c:var(--red)">重要な警告<small>priority 7 以上</small></h2>\n{warn_html}\n' if big else "") + f"""
<h2>手順ごとの結果</h2>
<div class="cards">
{chr(10).join(cards)}
</div>
<h2 style="--c:var(--amber)">軽微な警告<small>{small} 件</small></h2>
<details><summary>手順ごとの内訳</summary><ul>{per or '<li>なし</li>'}</ul></details>
"""
    (ctx.rd / "index.html").write_text(head + "<main>" + body + "</main>" + tail, encoding="utf-8")


def cmd_report(ctx, args):
    state = ctx.load()
    blockers_ = []
    for s in ctx.steps:
        st = status_of(ctx, state, s)
        if st not in TERMINAL:
            blockers_.append(f"{s.id} {s.title}: {LABEL.get(st, st)}")
        elif st == "failed" and not s.fail_priority:
            blockers_.append(f"{s.id} {s.title}: 材料が出ませんでした（ログ {step_state(state, s.id).get('log', '')}）。直して `run {s.id}` をもう一度するか、`skip {s.id} --reason …`")
    for s, r in stale_steps(ctx, state):
        blockers_.append(f"{s.id}: 材料が {r} より前のもの（`run {s.id}` をもう一度）")
    if not (ctx.rd / "TODO.html").exists():
        blockers_.append("TODO.html がありません（templates/TODO.html から作る。references/report-html.md）")
    todos = checklist_todos(ctx, state)
    for num, lines in todos.items():
        blockers_.append(f"prerelease-check-list.md の節 {num} に {{TODO}} が {len(lines)} 行（例: {lines[0][:60]}）")
    dec = subprocess.run([sys.executable, str(HERE / "decisions.py"), "check"], cwd=ctx.root, capture_output=True, text=True)
    if dec.returncode != 0 and not state.get(ACKED):
        blockers_.append("decisions.py check が通りません（問題をチェックリスト 1 の memo に書いたら `report --ack-decisions`）:\n    "
                         + "\n    ".join(dec.stdout.strip().splitlines()[-2:]))
    if args.ack_decisions:
        with ctx.locked():
            state = ctx.load()
            state[ACKED] = True
            ctx.save(state)
        blockers_ = [b for b in blockers_ if not b.startswith("decisions.py")]
    if args.summary_file:
        args.summary = Path(args.summary_file).read_text(encoding="utf-8")
    if not args.summary:
        blockers_.append("--summary \"<リリースノートの要約。100 字以内の文を 3 文（最大 5 文）>\" がありません")
    else:
        bad = validate_summary(args.summary)
        if bad:
            blockers_.append(bad)
    if blockers_:
        print("❌ まだ報告できません:")
        for b in blockers_:
            print("  - " + b)
        return 1
    stop_serve(ctx)
    big, small = collect_warnings(ctx, state)
    build_index(ctx, state, args.summary, big, small)
    n_todo = count_todo_items(ctx)
    rd = ctx.rd.resolve()
    head = "⚠️ リリース前チェック完了" if big else "✅ リリース前チェック完了"
    out = [head, "", f"- 結果: file://{rd / 'index.html'}", f"- TODO: file://{rd / 'TODO.html'}（{n_todo} 件）",
           f"- チェックリスト: file://{rd / 'prerelease-check-list.md'}", f"- リリースノート: file://{rd / 'release-note.md'}", "",
           "---", "", "## リリースノート概要", "", args.summary.strip(), "", "---", ""]
    if big:
        out += ["## ⚠️ 重要な警告", ""]
        for w in big:
            out += [f"### {w['title']}", "", f"priority {w['priority']}/10（{w['file']}）", ""]
        out += ["---", ""]
    out += ["## 軽微な警告", "", f"- {small} 件", f"- 過去の判断どおりで出さなかったもの: {judged_count(ctx)} 件（decisions/）",
            f"- 詳細: file://{rd / 'prerelease-check-list.md'}", "", "---"]
    text = "\n".join(out) + "\n"
    (ctx.work / "final-report.md").write_text(text, encoding="utf-8")
    print(text)
    return 0


def cmd_stop(ctx, args):
    print("止めました" if stop_serve(ctx) else "止める配信はありません")
    return 0


# ───────────────────────── lint ─────────────────────────

def lint(ctx):
    """手順の一覧と、SKILL.md・チェックリスト・script・references の食い違い。"""
    p = []
    ids = [s.id for s in ctx.steps]
    for i in {x for x in ids if ids.count(x) > 1}:
        p.append(f"手順の id が重複: {i}")
    for s in ctx.steps:
        for d in s.needs + s.after + s.refresh_after:
            if d not in ctx.by_id:
                p.append(f"{s.id}: 待ち先 {d} がありません")
        if s.kind not in ("script", "hybrid", "ai"):
            p.append(f"{s.id}: 種別 {s.kind} は script・hybrid・ai のどれか")
        if s.kind in ("script", "hybrid") and not s.cmds:
            p.append(f"{s.id}: {s.kind} なのに cmds が無い")
        if s.kind == "ai" and s.cmds:
            p.append(f"{s.id}: ai なのに cmds がある（hybrid にする）")
        if s.kind == "hybrid" and not s.artifact:
            p.append(f"{s.id}: hybrid には artifact が要る")
        for c in s.cmds:
            for a in c.argv:
                if a.startswith("{scripts}/") and not (HERE / a[len("{scripts}/"):]).exists():
                    p.append(f"{s.id}: script がありません: {a}")
        for r in s.refs:
            if not (SKILL_DIR / "references" / r).exists():
                p.append(f"{s.id}: references/{r} がありません")
        for d in s.decisions:
            if not (SKILL_DIR / "decisions" / d).exists():
                p.append(f"{s.id}: decisions/{d} がありません")
        if s.material and not s.material.startswith("tmp/"):
            p.append(f"{s.id}: 材料は tmp/ の下に置く: {s.material}")
    cyc = find_cycle(ctx.steps)
    if cyc:
        p.append("待ちが輪になっています: " + " → ".join(cyc))
    skill = (SKILL_DIR / "SKILL.md").read_text(encoding="utf-8")
    checklist = (SKILL_DIR / "prerelease-check-list.md").read_text(encoding="utf-8")
    skill_nums = set(re.findall(r"^## (\d+)\.", skill, re.M))
    check_nums = set(re.findall(r"^## (\d+)\.", checklist, re.M))
    step_nums = {s.id.split("-")[0] for s in ctx.steps} | {"7"}  # 7 = 報告（report）
    for n in sorted(skill_nums - step_nums, key=int):
        p.append(f"SKILL.md の「## {n}.」に対応する手順が workflow_steps.py にありません（手順を足したら一覧にも足す）")
    for n in sorted(check_nums - {s.checklist for s in ctx.steps if s.checklist}, key=int):
        p.append(f"チェックリストの「## {n}.」に対応する手順が workflow_steps.py にありません")
    for s in ctx.steps:
        if s.checklist and s.checklist not in check_nums:
            p.append(f"{s.id}: チェックリストに「## {s.checklist}.」がありません")
        if s.id.split("-")[0] not in skill_nums:
            p.append(f"{s.id}: SKILL.md に「## {s.id.split('-')[0]}.」の節がありません")
        if s.artifact and "*" not in s.artifact and s.artifact not in skill:
            p.append(f"{s.id}: 成果物 {s.artifact} が SKILL.md の「作業場所の置き方」にありません")
    return p


def cmd_lint(ctx, args):
    problems = lint(ctx)
    if problems:
        print(f"❌ 手順の一覧に {len(problems)} 件の食い違い:")
        for x in problems:
            print("  - " + x)
        return 1
    print(f"✅ 手順 {len(ctx.steps)} 件。SKILL.md・チェックリスト・script・references と食い違いなし")
    return 0


def main(argv=None):
    ap = argparse.ArgumentParser(description="prerelease の骨組み", formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--release-dir", help="既定は .local/release-v<版>")
    sub = ap.add_subparsers(dest="cmd", required=True)
    s = sub.add_parser("start"); s.add_argument("--force", action="store_true"); s.add_argument("--offline", action="store_true"); s.add_argument("--base")
    s = sub.add_parser("status"); s.add_argument("--json", action="store_true")
    sub.add_parser("next")
    s = sub.add_parser("run"); s.add_argument("ids", nargs="*"); s.add_argument("--scripts", action="store_true"); s.add_argument("--ignore-deps", action="store_true")
    s = sub.add_parser("brief"); s.add_argument("id")
    s = sub.add_parser("done"); s.add_argument("id"); s.add_argument("--note", default=""); s.add_argument("--ignore-deps", action="store_true")
    s = sub.add_parser("record"); s.add_argument("id"); s.add_argument("--status", choices=("done", "failed"), required=True); s.add_argument("--artifact"); s.add_argument("--note", required=True)
    s = sub.add_parser("skip"); s.add_argument("id"); s.add_argument("--reason", required=True)
    sub.add_parser("handoff")
    s = sub.add_parser("report"); s.add_argument("--summary"); s.add_argument("--summary-file"); s.add_argument("--ack-decisions", action="store_true")
    sub.add_parser("stop")
    sub.add_parser("lint")
    args = ap.parse_args(argv)
    if args.cmd == "start":
        return cmd_start(None, args)
    ctx = get_ctx(args)
    return {"status": cmd_status, "next": cmd_next, "run": cmd_run, "brief": cmd_brief, "done": cmd_done, "record": cmd_record,
            "skip": cmd_skip, "handoff": cmd_handoff, "report": cmd_report, "stop": cmd_stop, "lint": cmd_lint}[args.cmd](ctx, args)


if __name__ == "__main__":
    sys.exit(main())
