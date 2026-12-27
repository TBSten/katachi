# api

公開範囲・API の形・非推奨の時期への判断（手順 3・4）。形は [README.md](README.md)。

## このまま: .module の削除が予告より 1 版早い・ModuleResolver が渡す口の無い安定 API として残る
- decision: このまま
- file: katachi/src/main/kotlin/me/tbsten/katachi/dsl/ModuleResolver.kt
- quote: public fun interface ModuleResolver
- decided: 2026-11-10 261109-01 KATACHI-322
- by: 利用者（TODO.html）

手順 3 の p6。`.module` 系の非推奨 API を v0.4.0 で消した（KATACHI-234）のが、予告より 1 版早い。`ModuleResolver` / `ModulePath` は渡す口が無くなったのに注釈なしの public で残る。
利用者の一言:「使ってる方が悪いしほぼいないはず」。リリースノートで触れていれば、次の版でも同じ指摘は出さない。

## このまま: 安定 API の例外が FsPath（Experimental）を返す
- decision: このまま
- file: katachi/src/main/kotlin/me/tbsten/katachi/dsl/FileSelectionExceptions.kt
- quote: public val root: FsPath,
- decided: 2026-11-10 261109-01 KATACHI-327
- by: 利用者（TODO.html、「ギリ許容」）

手順 3 の p4。注釈なしの public な例外（`FileSelectionExceptions.kt`・`check/FileConstraintExceptions.kt` など）のプロパティが `@ExperimentalKatachiApi` の `FsPath` を返す。

## このまま: gitTracked() と FileSelection.GitTracked の別名
- decision: このまま
- file: katachi/src/main/kotlin/me/tbsten/katachi/dsl/FileSelections.kt
- quote: public fun gitTracked(): FileSelection = FileSelection.GitTracked
- decided: 2026-11-10 261109-01 KATACHI-327
- by: 利用者（TODO.html）

手順 3 の p2。同じものを指す名前が 2 つある。

## このまま: Experimental の機能だけが出す違反・例外が、注釈なしの public になっている
- decision: このまま
- file: katachi/src/main/kotlin/me/tbsten/katachi/check/CaptureViolations.kt
- quote: public class CaptureMismatch internal constructor(
- decided: 2026-11-10 261109-01 KATACHI-327
- by: 利用者（TODO.html、02:58 JST「現状維持」）

手順 3 の p3。`@ExperimentalKatachiApi` の機能だけが投げる・報告する違反と例外のクラスが、注釈なしの public になっている。261109-01 では `CaptureMismatch` など 24 件（一覧は Mac の `.local/release-v0.4.0/tmp/visibility-*-judged.md`）。
次のチェックでは、この 24 件に該当する宣言は要検討にしない。同じ種類の新しいクラスが出たら、この判断に該当しそうと添えて要検討に載せる（まとめて方針にするかは利用者に聞く）。

## このまま: v0.3.0 のプロパティの行（名前, 型）が、エラーにならずに「レシーバー, 名前」に読み替わる
- decision: このまま
- file: katachi-konsist/src/main/kotlin/me/tbsten/katachi/konsist/declarations/PropertyAllow.kt
- quote: receiver: String,
- decided: 2026-11-12 261112-01 KATACHI-368
- by: 利用者（スレッド、08:27 JST「ならやらないでいいや」）

手順 3 の p5。v0.3.0 の ``allow(`val`, "uiState", "StateFlow<*>")`` は v0.4.0 でもコンパイルが通り、拡張プロパティの行として読まれる。`not.allow` の行は何も禁止しなくなり、黙って通る。
型を書く方法は `.type(...)` だけで、困るのは古い行を残して上げた人だけ。型にしか見えない名前を止める手当ては入れない。リリースノートの移行表の注意書き（古い `not.allow` の行は黙って通る）だけにする。
次のチェックでは、この読み替えを要検討にしない。

## このまま: konsist・konture の DSL の receiver が sealed でなく、利用者が実装できる安定 API になっている
- decision: このまま
- file: katachi-konsist/src/main/kotlin/me/tbsten/katachi/konsist/KonsistScope.kt
- quote: public interface KonsistScope : KoScope
- decided: 2026-11-20 261119-01 KATACHI-391
- by: 利用者（チャット、TODO.html の問いへの答え）

手順 3 の p3。`KonsistScope`（`konsist { }` の receiver）が注釈なしの public interface で、sealed でない。core の DSL の receiver 11 個はすべて sealed。
実装は .internal の 1 つだけ。後から sealed にすると破壊的変更になる、と添えて聞いた。同じ判断を 3 つの型（`KonsistScope`・`KontureConstraintScope`・`KontureDefaultGraphShadows`）に 1 件ずつ書いている。
利用者の一言:「sealed にしないで確定」。

## このまま: konsist・konture の DSL の receiver が sealed でなく、利用者が実装できる安定 API になっている
- decision: このまま
- file: katachi-konture/src/main/kotlin/me/tbsten/katachi/konture/KontureConstraintScope.kt
- quote: public interface KontureConstraintScope : KontureDefaultGraphShadows
- decided: 2026-11-20 261119-01 KATACHI-391
- by: 利用者（チャット、TODO.html の問いへの答え）

手順 3 の p3。`KontureConstraintScope`（`konture { }` の receiver）が注釈なしの public interface で、sealed でない。core の DSL の receiver 11 個はすべて sealed。
実装は .internal の 1 つだけ。後から sealed にすると破壊的変更になる、と添えて聞いた。同じ判断を 3 つの型（`KonsistScope`・`KontureConstraintScope`・`KontureDefaultGraphShadows`）に 1 件ずつ書いている。
利用者の一言:「sealed にしないで確定」。

## このまま: konsist・konture の DSL の receiver が sealed でなく、利用者が実装できる安定 API になっている
- decision: このまま
- file: katachi-konture/src/main/kotlin/me/tbsten/katachi/konture/KontureDefaultGraphShadows.kt
- quote: public interface KontureDefaultGraphShadows
- decided: 2026-11-20 261119-01 KATACHI-391
- by: 利用者（チャット、TODO.html の問いへの答え）

手順 3 の p3。`KontureDefaultGraphShadows`（`KontureConstraintScope` の親として影をまとめる型）が注釈なしの public interface で、sealed でない。core の DSL の receiver 11 個はすべて sealed。
実装は .internal の 1 つだけ。後から sealed にすると破壊的変更になる、と添えて聞いた。同じ判断を 3 つの型（`KonsistScope`・`KontureConstraintScope`・`KontureDefaultGraphShadows`）に 1 件ずつ書いている。
利用者の一言:「sealed にしないで確定」。

## このまま: `KatachiDsl` が、他モジュールだけが使う DslMarker のまま注釈なしの public
- decision: このまま
- file: katachi/src/main/kotlin/me/tbsten/katachi/dsl/KatachiDsl.kt
- quote: public annotation class KatachiDsl
- decided: 2026-11-20 261120-01 KATACHI-404
- by: 利用者（スレッド、22:35 JST、TODO.html の問いへの答え）

手順 3 の p3（注釈なしの public の要検討）。`@KatachiDsl` を付けているのは `:katachi-konsist`・`:katachi-konture` の receiver だけで、kotlin.md の表の基準だと「他モジュール専用 → `@InternalKatachiApi`」になる。
利用者の一言:「今のままで良い。ユーザが DSL をラップする時にユーザのラッパー側で使う可能性があるため」。利用者に開いた安定 API として扱う。次のチェックでは要検討にしない。

## このまま: `NamePattern` が実質 `:katachi-konsist` だけの使われ方で、利用者向けの案内が無い
- decision: このまま
- file: katachi/src/main/kotlin/me/tbsten/katachi/dsl/NamePattern.kt
- quote: public class NamePattern private constructor(
- decided: 2026-11-20 261120-01 KATACHI-404
- by: 利用者（スレッド、22:35 JST「まあこのままかな」）

手順 3 の p3（Experimental の要検討）。main で使うのは `:katachi-konsist` の `.internal` だけで、利用者が書く場面が見つからない。
「このまま（ファイルの中身を検査する backend 向けの拡張点として Experimental のまま。KDoc に backend 向けと書く）」と「`@InternalKatachiApi` にして `.internal` へ移す」を並べて聞き、前者になった。KDoc に backend 向けの 1 段落を足した（KATACHI-404 の PR）。次のチェックでは要検討にしない。

## このまま: `nameWords` と 6 つの大文字小文字変換（`pascalCase` ほか）が、Experimental の `capture()` のための語なのに注釈なしの安定 API になっている
- decision: このまま
- file: katachi/src/main/kotlin/me/tbsten/katachi/dsl/Naming.kt
- quote: public val String.nameWords: List<String>
- decided: 2026-11-20 261120-01 KATACHI-404
- by: 利用者（判断カード、23:02 JST「全部おすすめで進める」）

手順 3 の p4（Experimental の要検討）。`nameWords`・`pascalCase`・`camelCase`・`kebabCase`・`snakeCase`・`screamingSnakeCase`・`flatCase` は v0.3.0 から同じ形の注釈なしの public で、KDoc は「`capture("x")` に付けると導出された capture になる」と書く（その `capture()` は Experimental）。
リリース後に `@ExperimentalKatachiApi` を足すと利用者に opt-in の書き換えが要るので 0.4.0 の前に聞いた。「このまま」と「注釈を付ける（sample の `pascalCase` に opt-in が要る）」を並べ、おすすめの前者になった。次のチェックでは要検討にしない。

## このまま: `String.mdFile()` は `markdownFile()` の別名として残す
- decision: このまま
- file: katachi/src/main/kotlin/me/tbsten/katachi/dsl/markdown/LayoutFiles.kt
- quote: mdFile
- decided: 2026-12-27 261227-01 KATACHI-588
- by: 利用者（スレッド、「String.mdFile() は別名として残す」）

手順 3 の公開範囲で、`mdFile()` が `markdownFile()` と同じ働きの別名として公開されていると指摘した。`.yml`・`.yaml` と同じく拡張子の別名として自然なので残す。
次のチェックでは、別名であること自体を指摘として出さない。

