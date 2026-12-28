package me.tbsten.katachi.script.internal

/** One message in both languages; [ScriptContext.pick] chooses when it is printed. */
internal class Msg(val ja: String, val en: String)

/** Every text the katachi command prints, in both languages. MessagesSpec holds the Japanese against docs/prh.yml. */
internal object Messages {
    val CommandSpecs: CommandSpecsMessages = CommandSpecsMessages
    val GradleFiles: GradleFilesMessages = GradleFilesMessages
    val Doctor: DoctorMessages = DoctorMessages
    val ScriptFile: ScriptFileMessages = ScriptFileMessages
    val Lint: LintMessages = LintMessages
    val LintNaming: LintNamingMessages = LintNamingMessages
    val LintDefinition: LintDefinitionMessages = LintDefinitionMessages
    val Probe: ProbeMessages = ProbeMessages
    val ProbeJdk: ProbeJdkMessages = ProbeJdkMessages
    val RunScript: RunScriptMessages = RunScriptMessages
    val Scaffold: ScaffoldMessages = ScaffoldMessages
    val ScaffoldPlan: ScaffoldPlanMessages = ScaffoldPlanMessages
    val ScaffoldGradleEdits: ScaffoldGradleEditsMessages = ScaffoldGradleEditsMessages
    val Context: ContextMessages = ContextMessages
    val Workdir: WorkdirMessages = WorkdirMessages
    val ScaffoldBuildFile: ScaffoldBuildFileMessages = ScaffoldBuildFileMessages
    val Usage: UsageMessages = UsageMessages
}

internal object CommandSpecsMessages {
    fun subcommandsGot(specName: Any?, names: Any?, value: Any?): Msg = Msg(
        ja = "$specName のサブコマンドは $names です（指定されたのは '$value'）",
        en = "The $specName subcommands are $names (got '$value')",
    )

    fun unknownOptionPutArguments(specName: Any?, arg: Any?): Msg = Msg(
        ja = "$specName: 知らないオプションです: $arg（Gradle に渡す引数は -- の後ろに）",
        en = "$specName: unknown option: $arg (put arguments for Gradle after --)",
    )

    fun optionGivenTwice(specName: Any?, option: Any?, first: Any?, second: Any?): Msg = Msg(
        ja = "$specName: $option が違う値で 2 回指定されています（$first と $second）。1 回だけ指定してください。",
        en = "$specName: $option was given twice with different values ($first and $second). Give it once.",
    )

    fun unknownOption(specName: Any?, arg: Any?): Msg = Msg(
        ja = "$specName: 知らないオプションです: $arg",
        en = "$specName: unknown option: $arg",
    )

    fun valueMustBe(arg: Any?, expected: Msg, value: Any?): Msg = Msg(
        ja = "$arg は ${expected.ja}です: $value",
        en = "$arg must be ${expected.en}: $value",
    )

    fun oneOf(values: List<String>): Msg = if (values.size == 2) {
        Msg(ja = "${values[0]} か ${values[1]} ", en = "${values[0]} or ${values[1]}")
    } else {
        Msg(ja = values.joinToString(" / ") + " のどれか", en = "one of " + values.joinToString(" / "))
    }
}

internal object GradleFilesMessages {
    fun failedEditRestored(fileUri: Any?, eMessage: Any?): Msg = Msg(
        ja = "$fileUri の書き換えに失敗しました。元に戻しました。（$eMessage）",
        en = "Failed to edit $fileUri. It was restored. ($eMessage)",
    )

    fun aliasTakenVersion(alias: Any?, content: Any?): Msg = Msg(
        ja = "別名 $alias が別の用途で使われています（[versions] $alias = \"$content\"）",
        en = "alias $alias is used for something else ([versions] $alias = \"$content\")",
    )

    fun aliasTakenItem(alias: Any?, table: Any?, other: Any?): Msg = Msg(
        ja = "別名 $alias が別の用途で使われています（[$table] $alias → $other）",
        en = "alias $alias is used for something else ([$table] $alias → $other)",
    )
}

internal object ScriptFileMessages {
    fun unknownInternalSubcommand(argsFirstOrNull: Any?): Msg = Msg(
        ja = "知らない internal サブコマンドです: $argsFirstOrNull",
        en = "Unknown internal subcommand: $argsFirstOrNull",
    )

    fun noSuchScript(fileUriOfScript: Any?): Msg = Msg(
        ja = "スクリプトが見つかりません: $fileUriOfScript ",
        en = "No such script: $fileUriOfScript ",
    )

    val kotlinNotPathInstall: Msg = Msg(
        ja = "kotlinr（古い Kotlin は kotlin）が PATH にありません。macOS・Linux は brew install kotlin、Windows は winget install JetBrains.Kotlin.Compiler で入れてください。",
        en = "kotlinr (kotlin for Kotlin before 2.4.10) is not on PATH. Install it with: brew install kotlin (macOS, Linux) or winget install JetBrains.Kotlin.Compiler (Windows)",
    )
}

internal object RunScriptMessages {
    /** `katachi agent`, `katachi agent test`, `katachi test`, `katachi compare-violations` (KATACHI-429). */
    fun removedCheckCommand(command: Any?): Msg = Msg(
        ja = "$command は無くなりました。検査は ${GRADLEW} <検査用モジュール>:test を直接実行します" +
            "（手順は katachi skill: gh skill install TBSten/katachi katachi か npx skills add TBSten/katachi --skill katachi で入れる）",
        en = "$command was removed. Run the check with ${GRADLEW} <verification module>:test directly " +
            "(the steps are in the katachi skill: get it with gh skill install TBSten/katachi katachi or npx skills add TBSten/katachi --skill katachi)",
    )

    fun removedForTheSkill(command: Any?): Msg = Msg(
        ja = "$command は無くなりました。導入と定義の更新は katachi skill の手順で進めます" +
            "（gh skill install TBSten/katachi katachi か npx skills add TBSten/katachi --skill katachi で入れる）",
        en = "$command was removed. Installing katachi and updating the definition follow the katachi skill's steps now " +
            "(get it with gh skill install TBSten/katachi katachi or npx skills add TBSten/katachi --skill katachi)",
    )

    fun scriptNeedsExtension(file: Any?): Msg = Msg(
        ja = "$file はスクリプトとして実行できません。katachi のスクリプトのファイル名は .katachi.kts で終わる必要があります（例: ${CLI_COMMAND}-setup.katachi.kts）",
        en = "$file cannot run as a script. The file name of a katachi script has to end with .katachi.kts (for example: $CLI_COMMAND-setup.katachi.kts)",
    )

    fun langEnvNotReadable(value: Any?, used: Any?): Msg = Msg(
        ja = "KATACHI_LANG=$value は読めません（ja か en を指定してください）。$used で出力します。",
        en = "KATACHI_LANG=$value is not readable (use ja or en). Printing in $used.",
    )

    fun unknownSubcommandSeeHelp(command: Any?): Msg = Msg(
        ja = "知らないサブコマンドです: $command（--help を見てください）",
        en = "Unknown subcommand: $command (see --help)",
    )
}

internal object ContextMessages {
    fun needsValue(option: Any?): Msg = Msg(
        ja = "$option に値がありません。",
        en = "$option needs a value.",
    )
}

internal object WorkdirMessages {
    fun moduleDirMustPath(value: Any?): Msg = Msg(
        ja = "--module-dir は Gradle ルートからの相対パスです（例: static-analysis/katachi）: $value",
        en = "--module-dir must be a path relative to the Gradle root (for example static-analysis/katachi): $value",
    )

    fun definitionDirMissing(dirUri: Any?, moduleDir: Any?): Msg = Msg(
        ja = "定義のディレクトリがありません: $dirUri 。scaffold をまだ実行していないか、置き場所が違います" +
            "（$moduleDir。違うなら --module-dir <パス> で置き場所を指定してください）",
        en = "The definition directory does not exist: $dirUri . Either scaffold has not run yet, or the location differs " +
            "($moduleDir; if it is wrong, pass --module-dir <path> to say where it is)",
    )

    fun ambiguous(candidates: Any?): Msg = Msg(
        ja = "作業用ディレクトリ（check-list.html と tmp/ のあるディレクトリ）が 2 つ以上あり、どれを使うか決められません:\n$candidates" +
            "使うほうを KATACHI_WORKDIR=<パス> で指定するか、使わないほうを検索範囲（いまの場所から 4 階層）の外に移してください。",
        en = "There are two or more working directories (directories with check-list.html and tmp/), and katachi cannot tell which one to use:\n$candidates" +
            "Pick one with KATACHI_WORKDIR=<path>, or move the others out of the search (4 levels below the current directory).",
    )

    fun misconfigured(configured: Any?, pathUri: Any?): Msg = Msg(
        ja = "KATACHI_WORKDIR（$configured）は作業用ディレクトリではありません（$pathUri に読める check-list.html がない）。" +
            "check-list.html のあるディレクトリを指すように直すか、KATACHI_WORKDIR を外してください。",
        en = "KATACHI_WORKDIR ($configured) is not a working directory (there is no readable check-list.html in $pathUri). " +
            "Point it at the directory with check-list.html, or unset it.",
    )

    fun unreadableCheckListsSkipped(fileUris: Any?): Msg = Msg(
        ja = "読めない check-list.html は、作業用ディレクトリとして使いません: $fileUris ",
        en = "Not using a check-list.html that cannot be read as a working directory: $fileUris ",
    )

    fun projectRootInOtherWorkTree(recordedUri: Any?, hereUri: Any?): Msg = Msg(
        ja = "チェックリストの meta.projectRoot（$recordedUri）は、いまいる場所とは別の作業ツリー（git worktree）です。" +
            "いまいる作業ツリーの $hereUri を検査し、ログもそこの build/katachi/ に置きます。記録した側を検査するときは、そちらで実行してください。",
        en = "meta.projectRoot in the check list ($recordedUri) is in another work tree (git worktree) than the current directory. " +
            "Checking $hereUri in this work tree instead, with the logs in its build/katachi/. To check the recorded one, run this from there.",
    )

    fun projectRootNotHoldingWorkdir(recordedUri: Any?, workdirUri: Any?, hereUri: Any?): Msg = Msg(
        ja = "チェックリストの meta.projectRoot は $recordedUri で、この作業用ディレクトリ $workdirUri のあるプロジェクトではありません。" +
            "プロジェクトを作業用ディレクトリごと写したか、移したようです。作業用ディレクトリのある $hereUri を検査します。" +
            "記録した側を検査するときは、そちらで実行してください。",
        en = "meta.projectRoot in the check list is $recordedUri , not the project that holds this working directory $workdirUri : " +
            "the project seems to have been copied or moved along with it. Checking $hereUri , which holds the working directory, instead. " +
            "To check the recorded one, run this from there.",
    )
}

internal object ScaffoldBuildFileMessages {
    val kotlinPluginNote: Msg = Msg(
        ja = "    // alias(libs.plugins.kotlin.jvm) と書かない。build-logic（includeBuild）経由で Kotlin plugin が\n" +
            "    // classpath にあると \"already on the classpath with an unknown version\" で失敗する。バージョンなしの\n" +
            "    // kotlin(\"jvm\") か、カタログに寄せるなら id(libs.plugins.kotlin.jvm.get().pluginId) を使う。\n",
        en = "    // Do not write alias(libs.plugins.kotlin.jvm). When the Kotlin plugin is already on the\n" +
            "    // classpath through build-logic (includeBuild), that fails with \"already on the classpath\n" +
            "    // with an unknown version\". Use the version-less kotlin(\"jvm\"), or\n" +
            "    // id(libs.plugins.kotlin.jvm.get().pluginId) if you want it to come from the catalog.\n",
    )
}
