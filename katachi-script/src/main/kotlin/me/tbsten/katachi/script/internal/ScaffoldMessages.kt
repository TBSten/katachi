package me.tbsten.katachi.script.internal

internal object ScaffoldMessages {
    fun unknownOption(it: Any?): Msg = Msg(
        ja = "scaffold: 知らないオプションです: $it",
        en = "scaffold: unknown option: $it",
    )

    val packageRequiredExamplePackage: Msg = Msg(
        ja = "--package が必要です（例: --package com.example.app）",
        en = "--package is required (for example: --package com.example.app)",
    )

    fun packageNotValidPackage(pkg: Any?): Msg = Msg(
        ja = "--package がパッケージ名として不正です: $pkg",
        en = "--package is not a valid package name: $pkg",
    )

    fun packageHasKotlinKeyword(pkg: Any?, keyword: Any?): Msg = Msg(
        ja = "--package に Kotlin の予約語（$keyword）が含まれています: $pkg。パッケージ名の途中には使えないので、別の名前にしてください。",
        en = "--package has the Kotlin keyword $keyword in it: $pkg. A keyword cannot be a package name segment, so use another name.",
    )

    fun moduleDirBlockedByFile(blockedUri: Any?, moduleDirUri: Any?): Msg = Msg(
        ja = "検査用モジュールを $moduleDirUri/ に作れません。$blockedUri がディレクトリではないためです（--force を付けても上書きしません）。そのファイルを動かすか、--module-dir で別の置き場所を指定してください。",
        en = "Cannot create the verification module in $moduleDirUri/: $blockedUri is not a directory (--force does not overwrite it). Move that file, or pass another place with --module-dir.",
    )

    fun fileBlockedByDirectory(blockedUri: Any?, moduleDirUri: Any?): Msg = Msg(
        ja = "$blockedUri はディレクトリなので、$moduleDirUri/ の検査用モジュールのファイルとして書けません（--force を付けても上書きしません）。そのディレクトリを動かすか、--module-dir で別の置き場所を指定してください。",
        en = "$blockedUri is a directory, so it cannot be written as a file of the verification module in $moduleDirUri/ (--force does not overwrite it). Move that directory, or pass another place with --module-dir.",
    )

    fun moduleDirDiffersWhat(moduleDir: Any?, moduleRecorded: Any?): Msg = Msg(
        ja = "--module-dir $moduleDir はチェックリストの記録（meta.moduleDir = $moduleRecorded）と違います。チェックリストのほうも $moduleDir に直してください。",
        en = "--module-dir $moduleDir differs from the check list (meta.moduleDir = $moduleRecorded). Change the check list to $moduleDir too.",
    )

    val cannotTellKatachiVersion: Msg = Msg(
        ja = "katachi のバージョンが分かりません。$KATACHI_RELEASES_PAGE を見て --katachi で指定してください。",
        en = "Cannot tell the katachi version. Look it up at $KATACHI_RELEASES_PAGE and pass it with --katachi.",
    )

    val couldNotDetectKotlin: Msg = Msg(
        ja = "Kotlin のバージョンを検出できませんでした。--kotlin で指定してください。",
        en = "Could not detect the Kotlin version. Pass it with --kotlin.",
    )

    val couldNotDetectEmbeddedKotlin: Msg = Msg(
        ja = "Kotlin のバージョンを検出できませんでした。buildSrc は Gradle に同梱の Kotlin（embeddedKotlin）を使っていて、" +
            "そのバージョンは ${GRADLEW} --version の Kotlin: の行に出ます。--kotlin で指定してください。",
        en = "Could not detect the Kotlin version. buildSrc uses the Kotlin that comes with Gradle (embeddedKotlin), " +
            "whose version ${GRADLEW} --version prints on its Kotlin: line. Pass it with --kotlin.",
    )

    fun couldNotReadKatachi(katachi: Any?): Msg = Msg(
        ja = "katachi のバージョンを読み取れませんでした: $katachi（0.4.0 のような形で指定してください）",
        en = "Could not read the katachi version: $katachi (give it in the form 0.4.0)",
    )

    fun catalogKeepsKatachiVersion(catalogUri: Any?, alias: Any?, existing: Any?, version: Any?): Msg = Msg(
        ja = "$catalogUri の katachi（$alias）は $existing のままです。カタログに無い項目だけ足すので、$version には変わらず、生成したモジュールは $existing を使います。$version を使うなら、カタログの $alias を直してください。",
        en = "The katachi entry ($alias) in $catalogUri stays at $existing. Only entries the catalog lacks are added, so it does not change to $version and the generated module uses $existing. To use $version, change $alias in the catalog.",
    )

    fun otherPackageTestsRemain(files: Any?): Msg = Msg(
        ja = "別のパッケージで作った検査用テストが残っています:\n    $files\n    このまま検査すると、古い定義も一緒に動きます。要らなければ、そのパッケージのディレクトリを消してください。",
        en = "Tests generated for another package are still there:\n    $files\n    They run together with the new definition. Delete that package's directory if you no longer need it.",
    )

    fun couldNotReadKotlin(kotlin: Any?): Msg = Msg(
        ja = "Kotlin のバージョンを読み取れませんでした: $kotlin",
        en = "Could not read the Kotlin version: $kotlin",
    )

    fun afterUpgradingRunScaffold(message: Any?): Msg = Msg(
        ja = "$message\n    上げてから、scaffold をもう一度実行してください。",
        en = "$message\n    After upgrading, run scaffold again.",
    )

    fun alreadyExistsAddForce(moduleDirUri: Any?): Msg = Msg(
        ja = "$moduleDirUri/ がすでに存在します。上書きするなら --force を付けてください。",
        en = "$moduleDirUri/ already exists. Add --force to overwrite it.",
    )

    fun unknownValuePreferencesTestframework(pref: Any?): Msg = Msg(
        ja = "preferences.testFramework の値を知りません（$pref。junit5 / kotest / kotest-free など）。チェックリストの値を直すか、消して検出した値に任せてから、もう一度実行してください。",
        en = "Unknown value in preferences.testFramework ($pref; expected junit5, kotest, kotest-free and so on). Fix the value in the checklist, or remove it to use the detected one, then run again.",
    )

    fun detected(detectedTfFrom: Any?): Msg = Msg(
        ja = "検出: $detectedTfFrom",
        en = "detected from $detectedTfFrom",
    )

    val defaultNoKotestDependency: Msg = Msg(
        ja = "デフォルト。kotest の依存が見つからない",
        en = "the default; no kotest dependency found",
    )

    fun unknownValuePreferencesDependencystyle(pref: Any?): Msg = Msg(
        ja = "preferences.dependencyStyle の値を知りません（$pref。catalog か literal）。チェックリストの値を直すか、消して検出した値に任せてから、もう一度実行してください。",
        en = "Unknown value in preferences.dependencyStyle ($pref; expected catalog or literal). Fix the value in the checklist, or remove it to use the detected one, then run again.",
    )

    val detectedCatalog: Msg = Msg(
        ja = "検出: $CATALOG_FILE",
        en = "detected: $CATALOG_FILE",
    )

    val noCatalogFile: Msg = Msg(
        ja = "$CATALOG_FILE が無い",
        en = "no $CATALOG_FILE",
    )

    fun useDepsLiteralFix(reason: Msg): Msg = Msg(
        ja = "${reason.ja}。--deps literal にするか、カタログの別名を直してください。",
        en = "${reason.en}. Use --deps literal, or fix the alias in the catalog.",
    )

    fun notWrittenCatalog(source: Msg): Msg = Msg(
        ja = "${source.ja}。catalog には書かない",
        en = "${source.en}; not written to the catalog",
    )

    val whatWillCreated: Msg = Msg(
        ja = "作成する内容",
        en = "What will be created",
    )
}
