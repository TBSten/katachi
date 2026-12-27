package me.tbsten.katachi.script.internal

internal object ScaffoldPlanMessages {
    fun packageName(pkg: Any?): Msg = Msg(
        ja = "パッケージ:   $pkg",
        en = "Package:      $pkg",
    )

    fun versionGiven(version: Any?): Msg = Msg(
        ja = "katachi:      $version（--katachi で指定。公開されているバージョンかは確かめていません）",
        en = "katachi:      $version (given with --katachi; whether it is published has not been checked)",
    )

    fun versionKatachiCommand(version: Any?): Msg = Msg(
        ja = "katachi:      $version（この katachi コマンドのバージョン）",
        en = "katachi:      $version (the version of this katachi command)",
    )

    fun latestReleaseGithub(version: Any?): Msg = Msg(
        ja = "katachi:      $version（GitHub の最新リリース）",
        en = "katachi:      $version (the latest release on GitHub)",
    )

    fun testFrameworkKotest(kotestSpecClassKotestStyle: Any?, source: Msg): Msg = Msg(
        ja = "テスト:       kotest の $kotestSpecClassKotestStyle（${source.ja}）",
        en = "Test framework: kotest, $kotestSpecClassKotestStyle (${source.en})",
    )

    fun testFramework(tf: Any?, source: Msg): Msg = Msg(
        ja = "テスト:       $tf（${source.ja}）",
        en = "Test framework: $tf (${source.en})",
    )

    fun dependenciesCatalogAppended(source: Msg, catalogUri: Any?): Msg = Msg(
        ja = "依存:         catalog（${source.ja}。$catalogUri に追記）",
        en = "Dependencies: catalog (${source.en}; appended to $catalogUri)",
    )

    val nothingAppendEveryEntry: Msg = Msg(
        ja = "              追記なし（必要な項目はすべてある）",
        en = "              nothing to append (every entry is already there)",
    )

    fun dependenciesLiteral(source: Msg): Msg = Msg(
        ja = "依存:         literal（${source.ja}）",
        en = "Dependencies: literal (${source.en})",
    )

    fun moduleModuleDir(moduleDirUri: Any?, moduleGradlePath: Any?): Msg = Msg(
        ja = "モジュール:   $moduleDirUri/（$moduleGradlePath。--module-dir）",
        en = "Module:       $moduleDirUri/ ($moduleGradlePath; from --module-dir)",
    )

    fun moduleMetaModuledirRecorded(moduleDirUri: Any?, moduleGradlePath: Any?): Msg = Msg(
        ja = "モジュール:   $moduleDirUri/（$moduleGradlePath。チェックリストの meta.moduleDir）",
        en = "Module:       $moduleDirUri/ ($moduleGradlePath; meta.moduleDir in the check list)",
    )

    fun moduleDefault(moduleDirUri: Any?, moduleGradlePath: Any?): Msg = Msg(
        ja = "モジュール:   $moduleDirUri/（$moduleGradlePath。デフォルト）",
        en = "Module:       $moduleDirUri/ ($moduleGradlePath; the default)",
    )

    fun sources(srcDirUri: Any?): Msg = Msg(
        ja = "ソース:       $srcDirUri/",
        en = "Sources:      $srcDirUri/",
    )

    fun ignoreBuild(ignored: Boolean, gitignoreUri: Any?): Msg = Msg(
        ja = "build/ を無視: " + if (ignored) "済み（.gitignore で除外済み）" else "$gitignoreUri に /build を書く",
        en = "Ignore build/: " + if (ignored) "already (excluded by .gitignore)" else "write /build to $gitignoreUri",
    )

    fun addRoot(yesNoRootNeedsPlugin: Any?, rootBuildNameUri: Any?): Msg = Msg(
        ja = "ルートに追加: $yesNoRootNeedsPlugin ($rootBuildNameUri)",
        en = "Add to root:  $yesNoRootNeedsPlugin ($rootBuildNameUri)",
    )

    val addRootNoRootBuildFile: Msg = Msg(
        ja = "ルートに追加: no（ルートの build ファイルはありません）",
        en = "Add to root:  no (there is no root build file)",
    )

    fun subprojectDeclaresKotlinPlugin(moduleGradlePath: Any?, kotlinPlugin: Any?): Msg = Msg(
        ja = "              サブプロジェクトが Kotlin プラグインをバージョン付きで宣言しているため、ルートには足さず $moduleGradlePath にバージョンを書きます（$kotlinPlugin）\n" +
            "                 Gradle が「The Kotlin Gradle plugin was loaded multiple times ...」と警告しますが、この構成では想定どおりです",
        en = "              A subproject declares the Kotlin plugin with a version, so it is not added to the root; the version goes into $moduleGradlePath ($kotlinPlugin)\n" +
            "                 Gradle warns \"The Kotlin Gradle plugin was loaded multiple times ...\"; that is expected with this setup",
    )

    fun addInclude(yesNoSettingsNeedsInclude: Any?, settingsNameUri: Any?): Msg = Msg(
        ja = "include 追加: $yesNoSettingsNeedsInclude ($settingsNameUri)",
        en = "Add include:  $yesNoSettingsNeedsInclude ($settingsNameUri)",
    )

    fun addPluginmanagement(needed: Any?, missing: String?): Msg = Msg(
        ja = "pluginManagement に追加: $needed" + (missing?.let { "（$it）" } ?: ""),
        en = "Add to pluginManagement: $needed" + (missing?.let { " ($it)" } ?: ""),
    )

    val developers: Msg = Msg(
        ja = "mavenLocal:   有効（開発者向け）",
        en = "mavenLocal:   on (for developers)",
    )

    val nothingWrittenDryRun: Msg = Msg(
        ja = "--dry-run のため何も書きませんでした。",
        en = "Nothing was written (--dry-run).",
    )

    fun keptAlreadyThere(architectureKtUri: Any?): Msg = Msg(
        ja = "すでにあるので残しました: $architectureKtUri",
        en = "Kept (already there): $architectureKtUri",
    )

    val created: Msg = Msg(
        ja = "== 作成しました ========================================",
        en = "== Created =============================================",
    )
}
