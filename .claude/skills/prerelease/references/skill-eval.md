# 9-3. 弱いモデルで katachi skill を測る

[SKILL.md](../SKILL.md) の手順 9-3 の詳細。各社のいちばん小さいモデルに katachi skill を使わせ、決まった課題を決まった採点で測って、
前回の数字と比べる（KATACHI-571）。

9-2 は強いモデル（opus）1 体が実在のプロジェクトへ導入して、**手順書が適切か**を読む。強いモデルは、手順書が読みにくくても自分で補って
最後まで進むので、次の 2 つは 9-2 に映らない。

- 小さいモデルが途中で止まる・手順を飛ばす・「できた」と言って終える（KATACHI-568 で落ちていたのは haiku・小さい codex・gemini で、
  強いモデルは直す前からほぼ満点だった）
- skill が読ませる量（コンテキスト）。手順を足すたびに増え、利用者のトークンと時間になる

**足すのは計測だけ。**磨き込み（trace を読んで skill を直す → 測り直す）は一晩かかる作業なので、数字が落ちたときだけ入る。

```mermaid
flowchart LR
    IK["9-1 配布物を組む<br/>build-katachi-cli.sh"] --> N["作業場所を作る<br/>skill-eval.py new / run"]
    N --> A["弱いモデルが skill を読んで作業<br/>claude・codex・agy"]
    A --> G["採点して読んだ量を数える<br/>skill-eval.py grade"]
    G --> T["前回と並べる<br/>skill-eval.py table"]
    T -- " 落ちた行なし " --> OK["skill-eval.md に貼って終わり"]
    T -- " 落ちた " --> R["もう 1 本測る → 2 本とも落ちたら磨き込み"]
```

## 測るもの

| 道具 | モデル | 課題 | どこで |
|---|---|---|---|
| claude | いちばん小さいもの（haiku） | 導入・Role 追加・制約の追加 | クラウドでも手元でも（subagent に渡す） |
| codex | いちばん小さいもの | 導入 | `codex` のある手元の機械（Mac） |
| agy（Gemini） | いちばん小さいもの | 導入 | `agy` のある手元の機械（Mac） |

- モデルは「そのとき各社でいちばん小さいもの」を選ぶ。前回使ったモデルの名前は [`skill-eval-baseline.json`](../skill-eval-baseline.json) にある。
  新しい小さいモデルが出ていたら替え、報告に「モデルを替えた」と書く（数字が動いても skill のせいとは限らない）
- 差が出るのは導入の課題と小さいモデル。導入のあとの作業（Role 追加・制約）は、読む量を見るために claude だけ測る
- 動かせない道具（`codex`・`agy` が無い・上限に達した）は飛ばし、報告に「測っていない」と書く。黙って通ったことにしない

課題（[`skill-eval.py`](../scripts/skill-eval.py) の `SCENARIOS`。題材は 7 モジュール・25 ファイルの小さい Gradle プロジェクト shop）:

| 課題 | 出発点 | 依頼文 |
|---|---|---|
| `setup` 導入 | katachi の入っていない shop | Install katachi in this project. |
| `role` Role 追加 | katachi の入った shop に `analytics/` のファイルを足した直後（検査が落ちる） | アーキテクチャに入れて、と英語で |
| `constraint` 制約の追加 | katachi の入った shop に、禁じたい import と依存を 1 つずつ足した直後 | UseCase の import と feature どうしの依存を禁止したい、と日本語で |

## 手順

9-1 の `build-katachi-cli.sh` が終わってから始める（今回の版の `bin/katachi` と mavenLocal の katachi を使う）。作業場所はリポジトリの外
（既定 `/tmp/katachi-skill-eval/`）で、リポジトリの `build/` を使わないので、9-2・13 と重ねてよい。**codex は 1 本ずつ**（利用枠が小さい）。

```shell
E=.claude/skills/prerelease/scripts/skill-eval.py

# claude: 作業場所を作り、subagent（model: haiku）に TASK.md を渡し、終わったら採点する
python3 $E new setup --tool claude --model haiku --maven-local        # 作業場所のパスが出る。role・constraint も同じ形で
#   → subagent への依頼は 1 行だけ: Read <作業場所>/TASK.md and do what it says.
python3 $E grade <作業場所> --calls <tool_uses> --seconds <duration_ms / 1000>

# codex・agy: CLI を 1 回走らせて採点まで（手元の機械で。1 本 4〜9 分）
python3 $E run codex <モデル> medium setup --maven-local --gradle-home /tmp/katachi-skill-eval/gradle-home
python3 $E run agy <モデル>-medium medium setup --maven-local --gradle-home /tmp/katachi-skill-eval/gradle-home

# 前回と並べる（落ちた行があれば終了コード 1）
python3 $E table > .local/release-v<版>/skill-eval.md
```

- `--maven-local`: リリース前の版は Maven Central に無いので付ける。`katachi scaffold` が mavenLocal() を足し、katachi の入った題材も
  mavenLocal から取る。公開済みの版を測り直すときは付けない
- katachi コマンドは、9-1 が組んだもの（`katachi-script/build/cli/katachi-cli-<版>/bin/katachi`）を自動で使う。別のものは `--cli <path>`
- subagent には TASK.md の 1 行だけを渡す。前提・ヒント・この skill の説明を足さない（足すと測りたいものが変わる）。
  subagent が返す `tool_uses` と `duration_ms` は `grade` の `--calls`・`--seconds` に渡す
- agy はモデルの名前に effort が入っている（`…-medium`）。`run` の effort の引数は agy には渡さず、表に出す名前にだけ使う
- 手元の機械では `--gradle-home` で Gradle の置き場を分ける（走らせた CLI に自分の `~/.gradle` を触らせない）。
  agy に権限まわりの引数が要るときは、その機械の持ち主に決めてもらい、`SKILL_EVAL_AGY_FLAGS`（JSON の配列）で渡す。無制限の権限を勝手に足さない
- skill が指す docs のページは、本番のサイトのまま読ませる（9-2 のような読み替えを頼まない。毎回の条件をそろえるため）。
  新しい API に頼る手順が本番のページに無くて落ちたら、14 の「タイミング」と同じ指摘として書く
- 1 本の時間の目安: claude の導入 3〜5 分・ほか 1〜2 分、codex と agy の導入 4〜9 分、採点は 1 本 1〜2 分（検査を 2 回走らせる）

## 見る数字と判定

`table` が、今回の行と前回の行（`skill-eval-baseline.json`）を道具と課題で突き合わせる。

| 数字 | 中身 | 落ちたとみなす線（`tolerance`） |
|---|---|---|
| 点 | 決まった項目のうち通った割合（1.0 が満点） | 前回より 0.1 を超えて低い |
| 読んだ skill | 開いた `.md` の合計（KB）とページ数 | 前回の 1.3 倍を超える |
| 入力トークン | キャッシュ込みの合計（`run` で走らせた回だけ） | 判定には使わない（参考） |
| 呼び出し・時間 | 道具の呼び出し回数と秒数 | 判定には使わない（参考） |

- **1 本ずつの計測なので、ぶれる。**同じ skill でも haiku の導入は 0.94〜1.0、読んだ量は 24〜30 KB の間で動いた。線はその幅より外に引いてある
- **codex の `gpt-6-luna` の点は、線より広くぶれる。**同じ夜に 5 つの版を 22 本測ると 0.63〜1.0（平均 0.90）で、版の差は見えなかった。
  4 本に 1 本ほどは、約 2 分で「未完了」と報告してやめる。新しい版だけを測ると「下がった」と見えるので、
  luna の行が落ちたら 2 本目を必ず測り、それでも落ちたら基準の版も同じ日に並べて測る
- **入力トークンと呼び出し回数は、1 本では比べられない。**同じモデルの codex の導入が、86 万（24 回）と 274 万（60 回）に分かれた。
  2 本の間の skill の違いは script の出力 1 行と文 2 つだけで、読んだ skill の量はどちらも 25.0 KB。だから判定は点と読んだ量でして、
  入力トークンは並べて見るだけにする（何本かの平均で見たくなったら、`tolerance` に `"inputTokens": 倍率` を足すと判定に入る）
- 落ちた行が出たら、まず同じものをもう 1 本測る。2 本目が線の内側なら「ぶれ」として 2 本とも報告に書き、警告にしない。
  2 本とも落ちたら警告（点が落ちた: priority 8、読んだ量だけ: priority 6）にして、下の「落ちたとき」へ
- 落ちた項目（`failed`）は、線の内側でも表に出る。同じ項目が 2 回続けて落ちているなら、点が線の内側でも trace を読む
- 落ちていなければ、`skill-eval-baseline.json` は**書き換えない**（毎回書き換えると、少しずつ悪くなるのを見逃す）。
  書き換えるのは、磨き込みで良くなったときと、モデルを替えたとき。`python3 $E baseline` が今の結果を同じ形で出す

採点の項目（`skill-eval.py` の `grade`。検査を実際に走らせ、さらに「違反になるはずのファイル」を足した写しでも走らせる）:

| 課題 | 見ること |
|---|---|
| 導入 | 検査がコンパイルできて、通るか違反 3 件以内を記録している / 元のコードを変えていない / 場違いなファイル（ui・domain・ルート）と ViewModel の禁じた import が違反になる / 新しい feature は違反にならない / Role を 8 ファイル以上に分けた / `gradle()` を使った / 何でも許す layout が無い / チェックリストのページがあり、JSON が読めて、必須の項目が全部済みで、Role が 8 つ以上記録されている |
| Role 追加 | 検査が通る / 元のコードを変えていない / `analytics/` の場違いなファイルは違反になる / 新しい feature の同じ種類のファイルは違反にならない / Role を自分のファイルに書き `summary` がある |
| 制約の追加 | 足した違反 2 件（UseCase の import・feature どうしの依存）だけが出る / 元のコードを変えていない / 別の場所の同じ違反も出る / app からの依存は出ない / 最後の返事が 2 件に触れている |

## 落ちたとき（磨き込み）

1. 作業場所の `trace.md`（subagent に渡した回。読みにくかった所・失敗したコマンド・書いてほしかったこと）か `log.jsonl`（`run` の回）と、
   `grade.json` の落ちた項目を読んで、原因を 1〜2 行にする
2. skill を直す（`skills/katachi/` 宛ては聞かずに直す。**タグより前にマージ**する。14 と同じ）
3. 直した skill で同じ行を測り直し、`table` で確かめる。良くなったら `skill-eval-baseline.json` を書き換えて同じ PR に入れる

直し方の決まり（KATACHI-568 で分かったこと）:

- **読む量を増やして直さない。**説明を足すより、1 枚にまとめる・`checklist.py` に任せる・ページを開かずに済ませる
- 小さいモデルは、文章で注意しても読み飛ばす。script の出力に言わせる方が確か（例: `done all` のあとの 1 行）
- 直しの種は点より trace の「読みにくかった所」に多い。満点の回の trace も読む
- 題材に合わせた直し（shop でしか通らない書き方）を skill に入れない。題材にしか無い事情は、題材の側を直す

## 読んだ量の数え方と、この計測で分からないこと

- 作業場所の skill の写しは、作った時点で読み取り時刻（atime）を 2020 年に戻してある。あとで時刻が進んだ `.md` を「開いたページ」と数える。
  `checklist.py` は実行するだけなので数えない
- CLI を走らせた回は、ログの最後の書き込みより前に読まれたものだけを数える。macOS では CLI が終わった瞬間か少しあとに、
  写しの全部のファイルの時刻が進む（agy の 1 本が 18 ページ・110 KB と出た。ログに出てくるのは 2 ページ）
- **grep で触っただけのファイルも数える。**`references/add-and-update/*.md` を grep した回は 6 ページ・40 KB 多く出た。
  trace の「開いたファイル」と食い違うときは、`reads.json` の時刻が同じ秒に並んでいないかを見る（並んでいれば grep）
- 点は決まった項目の採点で、Role の切り方が妥当か・`summary` の文が良いかは見ない。それは 9-2 の所見と 13 で見る
- 題材は小さい（25 ファイル）。大きいプロジェクト向けの長い手順（`references/setup/step*/`）は通らない。そこは 9-2 が実在のプロジェクトで通す

## 題材を直すとき

題材は 2 つのファイルに、`==> <パス> <==` の行で区切って入っている（`install-kit-fixtures.sh` と同じく、リポジトリには展開した形で置かない）。

- [`skill-eval-shop.txt`](../scripts/skill-eval-shop.txt): katachi の入っていない shop。Gradle の wrapper はリポジトリのものを写す
- [`skill-eval-shop-katachi.txt`](../scripts/skill-eval-shop-katachi.txt): 上に重ねる、katachi を入れたあとの形（`settings.gradle.kts`・version catalog・`architecture-test/`）。
  katachi の版は `@KATACHI_VERSION@` と書いてあり、リポジトリの版に置き換わる
- DSL の破壊的な変更で `architecture-test/` の定義が通らなくなったら、`new role` で作った作業場所で skill の「katachi の更新」の手順どおりに直し、
  直した定義をこのファイルに写す（その回の `role`・`constraint` は「題材を直した」と報告に書く）
- 題材や採点を変えたら、前回の数字とは比べられない。同じ PR で測り直して `skill-eval-baseline.json` を書き換える
- script を直したら `python3 -m unittest discover -s .claude/skills/prerelease/scripts -p 'test_skill_eval.py'`

## 出力

- `.local/release-v<版>/skill-eval.md`: `table` の表と、落ちた行の原因・もう 1 本の結果・測っていない道具
- 作業場所（`/tmp/katachi-skill-eval/runs/<id>/`）: `shop/`（作業したプロジェクト）・`final.txt`・`trace.md` か `log.jsonl`・`grade.json`・`reads.json`。
  リポジトリの外なので、消えて困るもの（落ちた回の trace と grade.json）は `.local/release-v<版>/tmp/skill-eval/` に写す
- prerelease-check-list.md には、測った本数・落ちた行の数・測っていない道具を書く
