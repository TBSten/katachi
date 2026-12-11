package me.tbsten.katachi.script.internal

internal object LintDefinitionMessages {
    fun evaluatingDefinition(command: Any?): Msg = Msg(
        ja = "定義を Gradle で評価しています: $command（初回は時間がかかります）",
        en = "Evaluating the definition with Gradle: $command (the first run takes a while)",
    )

    fun gradlewMissing(rootUri: Any?): Msg = Msg(
        ja = "lint: プロジェクトのルートに gradlew がありません（$rootUri）。lint は定義を Gradle で評価した結果を読むので、" +
            "プロジェクトの ./gradlew が要ります。",
        en = "lint: there is no gradlew in the project root ($rootUri). lint reads the definition as Gradle evaluates it, " +
            "so it needs the project's ./gradlew.",
    )

    fun definitionTaskMissing(module: Any?): Msg = Msg(
        ja = "lint: $module に katachiInternalDefinitionJson のタスクがありません。検査用モジュールに katachi の Gradle プラグイン" +
            "（me.tbsten.katachi、0.3 以降）を適用してください。モジュールの置き場所が違うなら --module-dir <パス> で指定します。",
        en = "lint: $module has no katachiInternalDefinitionJson task. Apply katachi's Gradle plugin " +
            "(me.tbsten.katachi, 0.3 or later) to the verification module. If the module is somewhere else, give it with --module-dir <path>.",
    )

    fun definitionNotEvaluated(command: Any?, status: Any?, details: Any?): Msg = Msg(
        ja = "lint: 定義を Gradle で評価できなかったので、点検していません（$command、終了コード $status）。\n" +
            "$details\n" +
            "定義を直してから、もう一度 katachi lint を実行してください。",
        en = "lint: the definition could not be evaluated by Gradle, so nothing was checked ($command, exit code $status).\n" +
            "$details\n" +
            "Fix the definition, then run katachi lint again.",
    )

    fun compileErrors(count: Any?, lines: Any?): Msg = Msg(
        ja = "コンパイルエラー（$count 件）:\n$lines",
        en = "Compile errors ($count):\n$lines",
    )

    fun moreErrors(count: Any?): Msg = Msg(
        ja = "  ほか $count 件",
        en = "  and $count more",
    )

    fun gradleOutputTail(lines: Any?): Msg = Msg(
        ja = "Gradle の出力（末尾）:\n$lines",
        en = "The end of Gradle's output:\n$lines",
    )

    val jsonNotWritten: Msg = Msg(
        ja = "このコマンドの実行で書かれたファイルがありません",
        en = "no file was written by this run",
    )

    fun definitionJsonUnreadable(path: Any?, reason: Any?): Msg = Msg(
        ja = "lint: Gradle が書いた定義の JSON を読めませんでした（$path）: $reason",
        en = "lint: could not read the definition JSON Gradle wrote ($path): $reason",
    )

    fun definitionJsonTooNew(version: Any?, supported: Any?): Msg = Msg(
        ja = "lint: 定義の JSON のバージョン（schemaVersion $version）がこの katachi コマンドの読めるバージョン（$supported）より新しいです。" +
            "katachi コマンドを更新してください。",
        en = "lint: the definition JSON's schemaVersion ($version) is newer than this katachi command reads ($supported). " +
            "Update the katachi command.",
    )
}
