package me.tbsten.katachi.script.internal

internal object ProbeMessages {
    fun settingsGradleKtsSettings(rootUri: Any?): Msg = Msg(
        ja = "settings.gradle.kts / settings.gradle が見つかりません。Gradle のルートディレクトリで実行してください（いまいるのは $rootUri）。",
        en = "settings.gradle.kts / settings.gradle not found. Run this in the Gradle root directory (you are in $rootUri).",
    )

    fun kotlinGradlePluginNeeds(min: Any?): Msg = Msg(
        ja = "Kotlin Gradle Plugin $min は Gradle $KGP_MIN_GRADLE 以上が要ります。Gradle のバージョンを読めなかったので、足りなければ Gradle も上げます。",
        en = "Kotlin Gradle Plugin $min needs Gradle $KGP_MIN_GRADLE or later. The Gradle version could not be read; upgrade Gradle too if it is older.",
    )

    fun gradleNeedsUpgradingToo(min: Any?, gradle: Any?): Msg = Msg(
        ja = "Gradle も上げる必要があります。Kotlin Gradle Plugin $min は Gradle $KGP_MIN_GRADLE 以上が要り、このプロジェクトは $gradle です（gradle/wrapper/gradle-wrapper.properties）。",
        en = "Gradle needs upgrading too. Kotlin Gradle Plugin $min needs Gradle $KGP_MIN_GRADLE or later, and this project uses $gradle (gradle/wrapper/gradle-wrapper.properties).",
    )

    fun gradleRecentEnoughKotlin(gradle: Any?, min: Any?): Msg = Msg(
        ja = "Gradle（$gradle）はそのままで足ります（Kotlin Gradle Plugin $min は Gradle $KGP_MIN_GRADLE 以上）。",
        en = "Gradle ($gradle) is recent enough (Kotlin Gradle Plugin $min needs Gradle $KGP_MIN_GRADLE or later).",
    )

    val askUserWhenKotlin: Msg = Msg(
        ja = "ユーザに確認してください（katachi skill の setup 0-2 の「Kotlin が古いとき」）。",
        en = "Ask the user (\"When Kotlin is too old\" in step 0-2 of the katachi skill's setup).",
    )

    val scaffoldStepWillStop: Msg = Msg(
        ja = "このままでは 2-1 の scaffold で止まります。ステップ 1 の解析に入る前に、ユーザに確認してください（katachi skill の setup 0-2 の「Kotlin が古いとき」）。",
        en = "As it is, scaffold in step 2-1 will stop. Ask the user before starting the analysis in step 1 (\"When Kotlin is too old\" in step 0-2 of the katachi skill's setup).",
    )

    fun projectUsesKotlinKatachi(version: Any?, min: Any?, whenLine: Any?, gradleLine: Any?): Msg = Msg(
        ja = "このプロジェクトの Kotlin は $version です。katachi は Kotlin $min 以降が要ります（古いコンパイラは katachi の metadata を読めず、architecture などがすべて Unresolved reference になる）。\n" +
            "    $whenLine\n" +
            "    Kotlin を上げるのは既存のビルドの変更なので、同意なしに上げないこと。同意を得たら Kotlin を $min 以降に上げます。\n" +
            "    $gradleLine",
        en = "This project uses Kotlin $version. katachi needs Kotlin $min or later (older compilers cannot read katachi's metadata, and every symbol such as architecture becomes an Unresolved reference).\n" +
            "    $whenLine\n" +
            "    Upgrading Kotlin changes the existing build, so do not do it without the user's consent. Once they agree, upgrade Kotlin to $min or later.\n" +
            "    $gradleLine",
    )

    fun projectUsesKotlinReadFrom(version: Any?, fileUri: Any?, min: Any?, whenLine: Any?, gradleLine: Any?): Msg = Msg(
        ja = """
                このプロジェクトの Kotlin は $version です（$fileUri から読みました）。katachi は Kotlin $min 以降が要ります（古いコンパイラは katachi の metadata を読めず、architecture などがすべて Unresolved reference になる）。
                    このファイルがプロジェクトの Kotlin のバージョンを決めていないなら（includeBuild したビルドや buildSrc など）、Kotlin は上げずに、scaffold に --kotlin <バージョン> を付けて実際のバージョンを渡してください。
                    $whenLine
                    Kotlin を上げるのは既存のビルドの変更なので、同意なしに上げないこと。同意を得たら Kotlin を $min 以降に上げます。
                    $gradleLine
            """.trimIndent(),
        en = """
                This project uses Kotlin $version (read from $fileUri ). katachi needs Kotlin $min or later (older compilers cannot read katachi's metadata, and every symbol such as architecture becomes an Unresolved reference).
                    If that file does not set the project's Kotlin version (an included build or buildSrc, for example), pass the actual version to scaffold with --kotlin <version> instead of upgrading Kotlin.
                    $whenLine
                    Upgrading Kotlin changes the existing build, so do not do it without the user's consent. Once they agree, upgrade Kotlin to $min or later.
                    $gradleLine
            """.trimIndent(),
    )
}
