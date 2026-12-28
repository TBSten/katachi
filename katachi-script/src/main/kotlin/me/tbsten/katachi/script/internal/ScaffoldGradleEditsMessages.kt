package me.tbsten.katachi.script.internal

internal object ScaffoldGradleEditsMessages {
    fun addedBuild(uri: Any?): Msg = Msg(
        ja = "$uri （/build を追加）",
        en = "$uri (added /build)",
    )

    fun appendedFollowing(catalogUri: Any?): Msg = Msg(
        ja = "$catalogUri （次の項目を追記）",
        en = "$catalogUri (appended the following)",
    )

    fun nothingAppendedEveryEntry(catalogUri: Any?): Msg = Msg(
        ja = "$catalogUri （追記なし。必要な項目はすべてあった）",
        en = "$catalogUri (nothing appended; every entry was already there)",
    )

    fun addedKotlinJvmPlugin(rootBuildUri: Any?): Msg = Msg(
        ja = "$rootBuildUri （Kotlin JVM プラグインを apply false で追加）",
        en = "$rootBuildUri (added the Kotlin JVM plugin with apply false)",
    )

    fun addedInclude(settingsUri: Any?): Msg = Msg(
        ja = "$settingsUri （include を追加）",
        en = "$settingsUri (added the include)",
    )

    fun addedRepositoriesPluginmanagement(settingsUri: Any?, missingText: Any?): Msg = Msg(
        ja = "$settingsUri （pluginManagement の repositories に $missingText を追加）",
        en = "$settingsUri (added $missingText to the repositories of pluginManagement)",
    )

    fun addedMavenlocalRepositoriesDependencyresolutionmanagement(settingsUri: Any?): Msg = Msg(
        ja = "$settingsUri （dependencyResolutionManagement の repositories に mavenLocal() を追加。開発者向け）",
        en = "$settingsUri (added mavenLocal() to the repositories of dependencyResolutionManagement; for developers)",
    )

    fun couldNotReadShape(settingsUri: Any?): Msg = Msg(
        ja = "$settingsUri の pluginManagement { } の形を読み取れなかったため、自動で書き換えませんでした。",
        en = "Could not read the shape of pluginManagement { } in $settingsUri, so it was not edited automatically.",
    )

    fun addFollowingPluginmanagementRepositories(settingsUri: Any?): Msg = Msg(
        ja = "$settingsUri の pluginManagement { repositories { } } に、次を足してください\n（pluginManagement { } が無ければ、ファイルの先頭に作ってください）。",
        en = "Add the following to pluginManagement { repositories { } } in $settingsUri\n(if there is no pluginManagement { }, create one at the top of the file).",
    )

    fun katachiSGradlePlugin(fails: Msg): Msg = Msg(
        ja = "katachi の Gradle plugin（$KATACHI_PLUGIN_ID）は Maven Central にあります。${fails.ja}",
        en = "katachi's Gradle plugin ($KATACHI_PLUGIN_ID) is on Maven Central. ${fails.en}",
    )

    fun couldNotFindWhere(settingsUri: Any?): Msg = Msg(
        ja = "$settingsUri の include 文の終わりを読み取れなかったため、include を自動で足しませんでした。",
        en = "Could not find where the include statement in $settingsUri ends, so the include was not added automatically.",
    )

    fun addFollowingLineAfter(settingsUri: Any?): Msg = Msg(
        ja = "次の1行を、$settingsUri の既存の include 文の後ろ（閉じ括弧より後）に足してください。",
        en = "Add the following line after the existing include statement in $settingsUri (after its closing parenthesis).",
    )

    fun hasNoDependencyresolutionmanagementRepositories(settingsUri: Any?): Msg = Msg(
        ja = "$settingsUri に dependencyResolutionManagement { repositories { } } が無いため、依存の解決先に mavenLocal() を足せませんでした（開発者向けの KATACHI_MAVEN_LOCAL）。",
        en = "$settingsUri has no dependencyResolutionManagement { repositories { } }, so mavenLocal() could not be added to where dependencies are resolved (KATACHI_MAVEN_LOCAL, for developers).",
    )

    fun noRepositoriesForDependencies(moduleGradlePath: Any?, moduleBuildFile: Any?): Msg = Msg(
        ja = "依存の解決先（repositories）がどこにも書かれていません。このままだと $moduleGradlePath のテストは「no repositories are defined」で止まります。" +
            "\n  $moduleBuildFile に repositories { mavenCentral() } を足してください（settings の dependencyResolutionManagement { repositories { } } に書いてもかまいません）。",
        en = "No repositories to resolve dependencies from are declared anywhere, so the tests of $moduleGradlePath stop with \"no repositories are defined\"." +
            "\n  Add repositories { mavenCentral() } to $moduleBuildFile (or to dependencyResolutionManagement { repositories { } } in settings).",
    )

    fun addMavenlocalHandRepositories(moduleGradlePath: Any?): Msg = Msg(
        ja = "  $moduleGradlePath が依存を解決している repositories { } に mavenLocal() を手で足してください。",
        en = "  Add mavenLocal() by hand to the repositories { } that $moduleGradlePath resolves its dependencies from.",
    )

    fun hasBuildscriptBlockNot(rootBuildUri: Any?): Msg = Msg(
        ja = "$rootBuildUri は buildscript { } を持つため、自動で書き換えませんでした。",
        en = "$rootBuildUri has a buildscript { } block, so it was not edited automatically.",
    )

    fun addFollowingLineInside(rootBuildUri: Any?): Msg = Msg(
        ja = "次の1行を、$rootBuildUri の buildscript { } の**後ろ**にある\nplugins { } の中に足してください（plugins { } が無ければ作ってください）。",
        en = "Add the following line inside the plugins { } block that comes **after** buildscript { }\nin $rootBuildUri (create plugins { } if there is none).",
    )

    fun nextTestArchitectureEmpty(modulePath: Any?): Msg = Msg(
        ja = "次: ${GRADLEW} $modulePath:test\n    architecture { } が空なので、すべてのファイルが Unexpected として報告されて\n    失敗するのが正常です。Unexpected 以外のエラーが出た場合だけが問題です。",
        en = "Next: ${GRADLEW} $modulePath:test\n    architecture { } is empty, so every file is reported as Unexpected and the test\n    fails. That is expected. Only errors other than Unexpected are a problem.",
    )

    // One English name for both languages, on purpose: Gradle writes the test name into a report file name, and under
    // a POSIX locale (a Docker or CI image without `LANG`) it cannot write a Japanese one, so a failing check ends
    // with "Could not generate test report" instead of the violations.
    const val PROJECT_MATCHES_DECLARATION_TEST_NAME: String = "the project matches its declaration"

    fun testFailsUntilAdded(modulePath: Any?): Msg = Msg(
        ja = "足すまで ${GRADLEW} $modulePath:test は失敗します。",
        en = "${GRADLEW} $modulePath:test fails until you add it.",
    )

    fun catalogRemapped(settingsUri: Any?): Msg = Msg(
        ja = "$settingsUri の versionCatalogs { } が $CATALOG_FILE 以外を使っている",
        en = "versionCatalogs { } in $settingsUri uses something other than $CATALOG_FILE",
    )
}
