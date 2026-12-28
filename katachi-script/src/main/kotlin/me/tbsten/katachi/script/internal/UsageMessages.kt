package me.tbsten.katachi.script.internal

internal object UsageMessages {
    val top: Msg = Msg(
        ja = """
katachi — katachi の導入と検査を手伝うコマンド

使い方:
  katachi doctor [--lang <en|ja>]
      Gradle が使う JDK のバージョン、プロジェクトの Kotlin のバージョン、git の有無を確かめる。
      JDK が足りなければ直し方を出して 1 を返す。

  katachi scaffold --package <com.example.app> [オプション]
      検査用モジュール（デフォルト architecture-test/。--module-dir で変える）を作成し、
      ビルドに組み込む。

      --package <pkg>     アプリのパッケージ名（必須）
      --katachi <version> katachi のバージョン（デフォルト: この katachi コマンドのバージョン）
      --kotlin <version>  Kotlin のバージョン（デフォルト: プロジェクトから検出）
      --no-konsist        katachi-konsist を使わない構成で生成する（ktFileContent { } が書けない）。
                          assert() に FileConstraintCheck() を渡さないので、gradle { } の hook に
                          書いた fileConstraint も評価されず、test は [UncheckedFileConstraint] で
                          失敗する（How to fix: Pass FileConstraintCheck() to assert()）
      --module-dir <path> 検査用モジュールの置き場所（デフォルト: architecture-test。katachi skill で
                          導入したプロジェクトは、そのときの設定 meta.moduleDir）
      --test-framework <junit5|kotest|kotest-<style>>
                          テストの雛形と依存（デフォルト: kotest の依存がプロジェクトにあれば kotest、
                          なければ junit5。katachi skill の設定 preferences.testFramework があればそれ）。
                          kotest は FunSpec で書く。kotest-<style> なら kotest の別の書き方で、
                          style は fun / string / should / describe / behavior / word / free /
                          feature / expect / annotation（例: kotest-free で FreeSpec）
      --deps <catalog|literal>
                          依存の書き方（デフォルト: gradle/libs.versions.toml があれば catalog。
                          katachi skill の設定 preferences.dependencyStyle があればそれ）。catalog は toml に
                          無い項目だけを足し、build.gradle.kts は libs.katachi のように参照する。
                          別名が別の用途で使われていると、明示したときは止まり、
                          デフォルトのときは literal にする
      --force             既存の検査用モジュールを上書きする
      --dry-run           何も書かずに、何をするかだけ出力する

  katachi lint [--module-dir <path>]
      Gradle で評価した定義（検査用モジュールの katachiInternalDefinitionJson の JSON）を読み、
      種類の違うファイルを1つの Role に抱えていそうなもの、Gradle のファイルを手書きで宣言した Role（制約を持つものは
      gradle { } の hook への移し方も出す）、Role の中に直書きした制約（ktFileContent・
      jsonFileContent などの <形式>FileContent・<形式>FileSchema・fileConstraint・konsist・konture。この点検だけ定義ファイルのソースを読む）、平たい group、小文字で始まる Role・group の名前、
      分けていないファイル、documented = false の候補を列挙する。
      プロジェクトの ./gradlew で定義を評価するので、定義がコンパイルできないときは点検せず、
      理由を出して 1 を返す。点検の結果では失敗にしない（0 を返す）。
      定義のディレクトリが無ければ（scaffold 前、置き場所の食い違い）1 を返す。
      --module-dir は検査用モジュールの置き場所で、scaffold の --module-dir と同じ（デフォルト:
      architecture-test。katachi skill で導入したプロジェクトは、そのときの設定 meta.moduleDir）。

  katachi <ファイル>.katachi.kts [<引数>...]
      katachi のコマンドを Kotlin で並べたスクリプトを実行する。katachi と
      defaultPackage などのデフォルト値は最初から使える（kotlin コマンドが要る）。
      引数はスクリプトの args に入る。コマンドはスクリプトのあるディレクトリで実行される
      （シェルのカレントではない）。execute() の戻り値は、捨てるとスクリプトの終了コードに
      反映されない。失敗を伝えるなら exitProcess(executeCommands(...)) と書く。

  katachi --version (-v)
  katachi --help

scaffold は Gradle のルートディレクトリで実行してください。

出力の言語: doctor の --lang、katachi skill の設定の言語、KATACHI_LANG（ja / en）、
ロケール（LC_ALL / LC_MESSAGES / LANG）の順に決める。どれも無ければ日本語。
""".trimIndent(),
        en = """
katachi - helps you set up and check katachi

Usage:
  katachi doctor [--lang <en|ja>]
      Checks the JDK Gradle uses, the project's Kotlin version and whether git is there.
      If the JDK is too old, says how to fix it and returns 1.

  katachi scaffold --package <com.example.app> [options]
      Creates the verification module (default architecture-test/; change it with --module-dir)
      and wires it into the build.

      --package <pkg>     The app's package name (required)
      --katachi <version> katachi version (default: the version of this katachi command)
      --kotlin <version>  Kotlin version (default: detected from the project)
      --no-konsist        Generate a setup that does not use katachi-konsist (no ktFileContent { }).
                          assert() gets no FileConstraintCheck(), so a fileConstraint written in a
                          gradle { } hook is not evaluated either, and the test fails with
                          [UncheckedFileConstraint] (How to fix: Pass FileConstraintCheck() to assert())
      --module-dir <path> Where the verification module goes (default: architecture-test; a project set up
                          with the katachi skill uses meta.moduleDir from that setup)
      --test-framework <junit5|kotest|kotest-<style>>
                          Test template and dependencies (default: kotest when the project depends on
                          kotest, else junit5; preferences.testFramework of the katachi skill wins).
                          kotest writes a FunSpec; kotest-<style> writes another Kotest style,
                          one of fun / string / should / describe / behavior / word / free /
                          feature / expect / annotation (kotest-free writes a FreeSpec)
      --deps <catalog|literal>
                          How dependencies are written (default: catalog when gradle/libs.versions.toml
                          exists; preferences.dependencyStyle of the katachi skill wins). catalog adds
                          only the missing entries to the toml, and build.gradle.kts refers to
                          them as libs.katachi and so on. When an alias is already used for
                          something else, an explicit --deps catalog stops; the default falls
                          back to literal
      --force             Overwrite an existing verification module
      --dry-run           Write nothing; only print what would be done

  katachi lint [--module-dir <path>]
      Reads the definition evaluated by Gradle (the JSON of the verification module's
      katachiInternalDefinitionJson) and lists Roles that seem to hold files of different kinds, hand-written Roles for Gradle files (ones with
      constraints also get the way to move them into a gradle { } hook), constraints written inline in a Role
      (ktFileContent, <format>FileContent and <format>FileSchema such as jsonFileContent, fileConstraint, konsist, konture;
      the only check that reads the definition source), flat groups, Role and
      group names starting with a lowercase letter, files not split, and candidates for
      documented = false.
      It evaluates the definition with the project's ./gradlew, so when the definition does not compile
      it checks nothing, prints why and returns 1. Findings never fail it (returns 0).
      Returns 1 if the definition directory does not exist (before scaffold, or a different location).
      --module-dir is where the verification module is, the same as scaffold's --module-dir (default:
      architecture-test; a project set up with the katachi skill uses meta.moduleDir from that setup).

  katachi <file>.katachi.kts [<argument>...]
      Runs a script that lines up katachi commands in Kotlin. katachi and the
      defaults such as defaultPackage are there from the start (needs the kotlin
      command). The arguments are the script's args. The commands run in the
      script's own directory (not the shell's current one). A return value of execute()
      that the script drops is not the script's exit status. To report a failure,
      write exitProcess(executeCommands(...)).

  katachi --version (-v)
  katachi --help

Run scaffold in the Gradle root directory.

Output language: --lang of doctor, then the language of the working directory's check list, then
KATACHI_LANG (ja / en), then the locale (LC_ALL / LC_MESSAGES / LANG). Japanese if none says.
""".trimIndent(),
    )
}
