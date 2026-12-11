package me.tbsten.katachi.script.internal

internal object LintMessages {
    fun unknownOption(it: Any?): Msg = Msg(
        ja = "lint: 知らないオプションです: $it",
        en = "lint: unknown option: $it",
    )

    val aiAgentInstructions: Msg = Msg(
        ja = "AI エージェント向けの指示",
        en = "AI agent instructions",
    )

    val staticAnalysisConfig: Msg = Msg(
        ja = "静的解析の設定",
        en = "static analysis config",
    )

    val filesDifferentKindsShare: Msg = Msg(
        ja = "種類の違うファイルが同居しています: ",
        en = "Files of different kinds share this Role: ",
    )

    val groupsPerToolConfig: Msg = Msg(
        ja = "ツールごとの設定ディレクトリを anyFile() / ignore() でまとめています: ",
        en = "Groups per-tool config directories with anyFile() / ignore(): ",
    )

    val declaresMainTestFiles: Msg = Msg(
        ja = "本体（main）とテスト（test）のファイルを同じ Role で宣言しています",
        en = "Declares main and test files in the same Role",
    )

    fun roleCheckNoRole(rolesSize: Any?): Msg = Msg(
        ja = "Role の点検: 種類の違うファイルを抱えていそうな Role は見つかりませんでした（$rolesSize 件を走査）。",
        en = "Role check: no role seems to hold files of different kinds ($rolesSize scanned).",
    )

    val roleCheckNeverFails: Msg = Msg(
        ja = "== Role の点検（失敗にはしません） ================================",
        en = "== Role check (never fails) ======================================",
    )

    fun definition(uriRoot: Any?): Msg = Msg(
        ja = "定義: $uriRoot",
        en = "Definition: $uriRoot",
    )

    fun rolesSeemHoldFiles(warningsSize: Any?, rolesSize: Any?): Msg = Msg(
        ja = "種類の違うファイルを1つの Role に抱えていそうなものが $warningsSize 件あります（$rolesSize 件を走査）。",
        en = "Roles that seem to hold files of different kinds: $warningsSize ($rolesSize scanned).",
    )

    val roleNameRoleStands: Msg = Msg(
        ja = "Role（\"Name\".role { }）は1種類のファイルを表し、種類の違うものを束ねるのは group です。\n" +
            "katachi skill の setup 3-2 の「1 つの Role = 1 種類のファイル」の3つの問いで見直し、分けるべきものは\n" +
            "種類ごとの Role に分けて group で束ねてください。\n" +
            "見直して1種類だと判断したものは、そのままでかまいません。",
        en = "A Role (\"Name\".role { }) stands for one kind of file; group is what bundles different kinds.\n" +
            "Review them with the three questions of \"one Role = one kind of file\" in step 3-2 of the katachi skill's setup,\n" +
            "and split what should be split into one Role per kind, bundled with group.\n" +
            "If you review a Role and decide it is one kind, leave it.",
    )

    fun gradleFilesDeclaredHand(names: Any?): Msg = Msg(
        ja = "Gradle のファイルを手書きの Role で宣言しています（Role: $names）。",
        en = "Gradle files are declared in hand-written Roles (Roles: $names).",
    )

    val gradleDeclaresWrapperSettings: Msg = Msg(
        ja = "gradle() が wrapper・settings・ビルドスクリプト・gradle.properties・\n" +
            "version catalog を種類ごとの Role に分けて宣言します（import me.tbsten.katachi.dsl.gradle.*）。\n" +
            "これらの Role を消して gradle() の1行に置き換えてください。buildSrc や includeBuild した\n" +
            "ビルドは gradle() の対象外なので、それだけは自分の Role に残します（この点検もその下は数えません）。",
        en = "gradle() declares the wrapper, settings, build scripts, gradle.properties\n" +
            "and the version catalog as one Role per kind (import me.tbsten.katachi.dsl.gradle.*).\n" +
            "Remove these Roles and replace them with the single line gradle(). buildSrc and included\n" +
            "builds are not covered by gradle(), so keep only those in your own Roles (this check skips them too).",
    )

    val gradleFilesInConstrainedRoles: Msg = Msg(
        ja = "Gradle のファイルを手書きの Role で宣言し、その Role に制約を付けています:",
        en = "Gradle files are declared in hand-written Roles that also carry constraints:",
    )

    val replacePlacementSingleLine: Msg = Msg(
        ja = "配置は gradle() の 1 行に置き換え、制約は gradle { buildScript { } }（settings なら settingsScript { }、\n" +
            "catalog なら versionCatalog { }）に移してください。buildScript { } の制約は、ルートを含む全モジュールの\n" +
            "build.gradle(.kts) を subject.files に受け取ります。1 つのモジュールだけを見るなら、制約の中で\n" +
            "subject.files をパスで絞ってください（例: subject.files.filter { it == \"app/build.gradle.kts\" }）。\n" +
            "gradle { } の中に katachi の Role と同じ名前の Role（\"BuildScript\".role { } など）を書くと重複の例外に、\n" +
            "gradle { } の外の Role でビルドファイルを宣言すると BuildScript と同じファイルを取り合って\n" +
            "[AmbiguousLayout] になります。制約は hook に書いてください。",
        en = "Replace the placement with the single line gradle() and move the constraints into\n" +
            "gradle { buildScript { } } (settingsScript { } for settings, versionCatalog { } for the catalog).\n" +
            "A buildScript { } constraint receives the build.gradle(.kts) of every module, the root included, in\n" +
            "subject.files. To look at one module only, narrow subject.files by path inside the constraint\n" +
            "(for example subject.files.filter { it == \"app/build.gradle.kts\" }).\n" +
            "A Role inside gradle { } with the same name as one of katachi's (\"BuildScript\".role { } and so on) is a\n" +
            "duplicate declaration error, and a Role outside gradle { } that declares a build file claims the same\n" +
            "file as BuildScript and becomes [AmbiguousLayout]. Write the constraints in the hook.",
    )
}
