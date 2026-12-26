# workflow.py — prerelease の骨組み

[SKILL.md](../SKILL.md) の「骨組み」の詳細（KATACHI-581）。prerelease は 20 以上の手順があり、順序・待ち・Gradle の排他・
Mac にしか回せないもの・成果物の形・チェックリストの記入・報告の形が、SKILL.md の文章と AI の記憶に頼っていた。
`workflow.py` は、それを **script が持つ**。AI は、判断が要るところ（サンプルの出来・画面の見え方・文書の妥当さ）だけをやる。

## 何が script で、何が AI か

| 決まっていること | 持ち主 | 具体 |
|------------------|--------|------|
| 手順の一覧・順序・待ち・排他・どの機械で回すか | script | `scripts/workflow_steps.py`（`needs`・`after`・`locks`・`where`） |
| script の手順を走らせる・ログ・終了コード・落ちたときの警告 | script | `run`（`tmp/workflow/<id>.log`） |
| 材料を作る | script | hybrid の `cmds`（`check-*.py`・`list-*.py` など） |
| AI に何を読ませ・何を書かせるか | script | `brief`（読む SKILL の節・references・decisions・材料・書く場所・警告の形・並列の区分） |
| 成果物の形（空・`{TODO}` 残り・警告の見出し・材料のあとに書かれたか） | script | `done` |
| 警告の集計・「重要な警告」の選別 | script | 成果物の `[WARN / priority N/10]` と、落ちた script |
| チェックリストの記入漏れ | script | `{TODO}` が残る節を `status` が出し、`report` が止まる |
| Mac に預けるもの・結果の写し | script | `handoff`・`record` |
| 結果の `index.html`・報告の形 | script | `report` |
| **材料を読んで妥当かを判断する・成果物を書く** | **AI** | `brief` の依頼書どおり（subagent に分けてよい） |
| **チェックリストの欄を埋める・TODO.html を作る・要約の文** | **AI** | オーケストレータ |

## 一回の流れ

```shell
W="python3 .claude/skills/prerelease/scripts/workflow.py"
$W start --base v0.4.0        # 1 前提チェック。STOP なら利用者に確認して start --force。--offline で Maven Central を見ない
$W status                     # 手順ごとの状態・チェックリストの未記入・次にやること
$W run --scripts              # 始められる script を全部。Gradle を使うものは 1 つずつ、使わないものは並列
$W brief 11                   # AI に渡す依頼書（tmp/workflow/briefs/11.md にも書く）
$W done 11                    # AI の仕事が終わった印。成果物の形を検査する
$W handoff                    # Mac で回す手順の依頼書（tmp/workflow/handoff-mac.md）
$W record 10-2 --status done --artifact <Mac の .md> --note "Mac で実行"
$W skip 9-2 --reason "Mac が使えない"   # 理由が必須。チェックリストの該当欄にも書く
$W report --summary "…"       # 全部終わっていれば、7 の報告を決まった形で出す（index.html もここで作る）
```

`--release-dir` は既定が `.local/release-v<版>`（`gradle/libs.versions.toml` の `katachi`）。`next` は、いま始められるものだけを出す。

## 手順の状態

```mermaid
stateDiagram-v2
    [*] --> pending
    pending --> handoff: Mac だけの手順をクラウドで見たとき（記録されない）
    pending --> done: script が通った
    pending --> failed: script が落ちた
    pending --> ran: hybrid の材料ができた
    ran --> done: AI の判断が済んだ（done が成果物を検査）
    pending --> done: ai の手順の done
    failed --> pending: 直して run をもう一度
    handoff --> done: record（Mac の結果）
    handoff --> failed: record
    pending --> skipped: skip（理由つき）
```

- `needs` は **done になってから**（失敗・スキップでは足りない。材料に依存する手順）。`after` は**終わってから**（失敗・スキップ・Mac に預けた、でもよい。順序と排他だけ）
- `locks`: `gradle` を持つ手順は同時に 1 つ。`run` は走らせる前に `pgrep -f GradleWrapperMain` で外の Gradle も確かめる。`display`（実 IDE の窓）も同じ
- `refresh_after`: 10-6 のように、あとで終わる手順（10-2）の結果を材料に入れたいもの。あとで終わったら `status` が「材料が古い」と出し、`report` が止まる
- 落ちた script は、`fail_priority`（8・10）の警告として「重要な警告」に自動で載る。hybrid の材料が出なかったときは警告ではなく、直して再実行か `skip`

## 成果物の約束

- 置き場は SKILL.md の「作業場所の置き方」。ログ・材料・下書きは `tmp/` の下
- 警告は `### [WARN / priority N/10] タイトル` の形だけ（`### [WARN /priority 8]` のような崩れは `done` が止める）
- `{TODO}` を残さない（成果物にも、チェックリストにも）。飛ばした手順は `skip` が理由を書く

## 足す・直すとき

手順を足す・名前を変える・成果物を変えるときは、次の 3 か所を合わせる。食い違いは `workflow.py lint` が出し、CI（ci.yml の `check`）でも走る。

1. `scripts/workflow_steps.py` に `Step(...)` を 1 つ（種別・待ち・成果物・チェックリストの節・読む references と decisions）
2. SKILL.md に `## <番号>.` の節と、「作業場所の置き方」の成果物の行
3. `prerelease-check-list.md` に `## <番号>.` の節

新しい検査の script は、(a) 判断がいらないなら終了コードで通る・落ちる（`kind="script"`）、(b) 材料を出すだけなら hybrid（材料は `tmp/`、成果物は AI が書く）。
判断を script にできる部分（表と実物の突き合わせ・版の食い違い・件数）は、できるだけ script にする。

## 決めたこと（KATACHI-581）

- 状態は `tmp/workflow/state.json`（`fcntl.flock` で重ならない。`run --scripts` と手の `done` が同時でも失わない）
- Mac の手順をクラウドで `run` すると断られる（`--ignore-deps` は Mac で `handoff` の依頼書どおりに回すときだけ）
- 10-3 は zip を組まずにソースで見る script にした（組み立ては CI の `ide-plugin-check.yml`・`publish.yml`）
- `index.html` は状態とチェックリストから作る。`templates/index.html` の見た目を使い、カードの中身は手順ごとの状態・警告の件数・チェックリストの行
- `TODO.html`（利用者がやること・決めること）は、判断が要るので AI が作る。`report` は在ることだけ確かめる
