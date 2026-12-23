# 14. katachi skill の版チェック

[SKILL.md](../SKILL.md) の手順 14 の詳細。

利用者は `gh skill install TBSten/katachi katachi` で skill を入れる。これは**最新のタグ付き Release の `skills/katachi/`** を入れるので
（`gh skill install` は版を指定しなければ最新の Release のタグを使う）、skill は**タグを打った時点の中身**が利用者に届く。
タグのあとに直しても、次のリリースまで利用者には届かない。だからタグの前に 1 回、skill がこのリリースの実装・ドキュメントと
合っているかを確かめる。

| 見るもの | 誰が見ているか | 14 で見ること |
|---|---|---|
| skill の `katachi <コマンド>` が CLI に在る・相対リンク・チェックリストの項目 id | CI の `KatachiSkillSpec` | 見ない（CI に任せる） |
| 手順書どおりに最後まで導入できるか | 9-1・9-2 | 見ない。14 は 9-2 が通っても残るずれを見る（実在の 1 プロジェクトが通らない API・古い版の書き方） |
| docs の記述と実装のずれ | 5（check-docs-against-impl） | 見ない。5 の API 差分の走査は docs だけで、`skills/katachi/` は走査の範囲に入っていない |
| skill の文章・コード例がガイドのルールに沿うか | 11 | 見ない |

```shell
python3 .claude/skills/prerelease/scripts/check-skill-version.py --release-dir .local/release-v<版>   # 材料を tmp/skill-version-material.md に書く
python3 .claude/skills/prerelease/scripts/check-skill-version.py --base <基準>                          # 標準出力に出すだけ。基準を指定する
```

- **オーケストレータが自分で走らせてよい**。Gradle を使わず 30 秒ほどで終わるので、どの手順とも重ねてよい（git の履歴を読むので、clone は `git fetch --unshallow --tags origin` 済みであること）
- 材料は `.local/release-v<版>/tmp/skill-version-material.md`。それを読んで、結果を `.local/release-v<版>/skill-version.md` に書く（下の「結果の形」）
- 始める前に [decisions/install.md](../decisions/install.md) と [decisions/process.md](../decisions/process.md) を読み、同じ判断は出し直さない
- 材料は**目安**（字句走査と単語の grep）。出てきた行が本当に古いのか、skill に足すべきかは、行の前後と実装を読んで決める

## 見ること

### 1. 古いものが残っていないか

| 材料の節 | 見方 | priority |
|---|---|---|
| 1-a import | 今の公開 API に無い import は、skill の手順を写した利用者の定義がコンパイルできない。`@InternalKatachiApi` だけが持つ名前を勧めていないかも見る | 8 |
| 1-b 消えた・動いた宣言 | 削除・改名の名前が skill に残っていれば古い。「同名が今もある」は、メンバが拡張に変わった・別の型へ動いたなど。書き方（import の要る・要らない、呼び方）が今の実装と合うか、実装を読む | 8 |
| 1-c 違反の種類 | skill が名指しする `[UnexpectedFile]` などが実装の `label` に無ければ、利用者が見る出力と skill の表が食い違っている | 7 |
| 1-d 「experimental」の行 | experimental と書いたのに昇格した・消えた名前。opt-in の案内（`@file:OptIn`）が要らなくなった・足りなくなった | 6 |
| 1-e 版・要件 | 版の直書きが今回の版と違う（`<version>` の置き場に具体の版が残っている、など）。Kotlin・JDK・Gradle の下限が `doctor`・`scaffold` の定数（`KOTLIN_MIN_*`・`JDK_MIN_MAJOR`・`KGP_MIN_GRADLE`・`KATACHI_MIN_*`）と違う | 下限の食い違いは 8、版の古い直書きは 5 |

- skill には版の直書きを増やさない（`<version>` と「`katachi --version`」で足りる）。直書きが要るなら、リリースのたびに直す場所としてここに載る
- skill の手順が前提にする katachi の最低版（`KATACHI_MIN_*`）より古い katachi を使う利用者に、skill がどう振る舞うか（手順 0 の `doctor` が止めるか）も、定数が動いていたら読み直す

### 2. 新しいものが入っているか

skill は「API は docs を読む」立てなので、増えた API の大半は skill に要らない。見るのは **skill の手順そのものが頼るもの**だけ。

| 材料の節 | 足すか決める基準 | priority |
|---|---|---|
| 2-a 増えた公開宣言 | skill の手順が利用者に書かせる・打たせるもの（導入・Role の追加・制約・違反の直しで使う DSL）か。docs にしか無い一般の API（`count` のような拡張）は要らない | 足りない: 6 |
| 2-b 増えた CLI のサブコマンド・オプション | skill が案内するコマンドの使い方が変わる・新しい選択肢が導入に効くか。`--dry-run` のように手順が使わなくてよいものは足さない | 足りない: 6 |
| 2-c 違反の種類の表 | 実装にある `label` が `fix-violations/README.md` の表に無ければ、利用者がその出力を見たとき skill が手がかりを持たない。出さない種類（`internal` の警告など）は要らない | 足りない: 6 |

- 手順 4 のリリースノートの「New features」「BREAKING CHANGE」の項目も、skill が頼る話があるか 1 件ずつ読む（材料にはリリースノートが入らないので、オーケストレータが `release-note.md` を見る）。BREAKING の移行表に書かれた書き換えが skill の例に残っていれば、1-b と同じ扱い
- `upgrade-katachi.md`（利用者が katachi を上げる手順）は、今回のリリースの破壊的変更で言い直すことが無いかも読む

### 3. タグまでに入れるもの（タイミング）

| 材料の節 | 見方 | priority |
|---|---|---|
| 3-a skill のコミット | **コミットしていない変更・push していない変更はタグに入らない**。基準からの skill のコミットが無いのに公開 API が動いている（1-b・2-a・2-b）なら、skill は前の版のまま配られるので、上の 1・2 のどれに当たるかを書く | 未コミットがある: 10 |
| 3-b docs の URL | 今の docs に無いページは 404（priority 7）。最新の凍結版に無く今の docs にだけ在るページは、**リリースの docs の deploy（タグで走る）が通るまで 404**。リリース後の確認（`Docs deploy` が緑・そのページが開く）を TODO.html の「操作」に入れる | 404: 7、deploy 待ち: 3 |
| 3-c 開発版を指していないか | `/katachi/dev/`・`-SNAPSHOT`・`-dev` を指す行は、リリースした skill から開発版に誘導する。0 件にする | 9 |

- skill を直す PR は**タグより前にマージする**。タグのあとにマージした skill の直しは、次のリリースまで利用者に届かない（届けたいなら patch リリース）
- 直す PR のマージ後に、材料をもう一度出して 3-a のコミットに載ったことを確かめる

## 結果の形

`skill-version.md` に次の順で書く。

1. 一言: 基準・今回の版・skill のコミット数・見つけた件数（priority 7 以上 n 件）
2. 古いもの（1）・足りないもの（2）・タイミング（3）の順に、1 件ずつ「どこ（ファイルと行）」「何が違うか（実装・docs 側の根拠へのリンク）」「直し方」「priority」
3. 過去の判断どおりで出さなかったもの（件数と見出し。`<details>`）
4. 「問題なし」とした節と、その確かめ方（例: 「1-a: import 7 行すべて今の公開 API に在る」）。件数 0 の節も、見たことが分かるように 1 行ずつ残す

- **`skills/katachi/` 宛ての指摘は、利用者に聞かず直す**（[decisions/process.md](../decisions/process.md) の方針）。この回の修正 PR に入れる。TODO.html に載せるのは、直し方が割れるもの（skill に足すか docs に任せるか、など）だけ
- 利用者が「足さない」「このまま」と答えたものは、`file: skills/katachi/…`・`quote:` つきで decisions/install.md に書き足す
- 直したあと、材料をもう一度出して指摘が消えたことを確かめる
