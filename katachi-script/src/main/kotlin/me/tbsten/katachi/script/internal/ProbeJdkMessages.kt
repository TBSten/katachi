package me.tbsten.katachi.script.internal

internal object ProbeJdkMessages {
    val toolchainversionGradleGradleDaemon: Msg = Msg(
        ja = "gradle/gradle-daemon-jvm.properties の toolchainVersion",
        en = "toolchainVersion in gradle/gradle-daemon-jvm.properties",
    )

    fun javaPath(onPath: Any?): Msg = Msg(
        ja = "PATH の java（$onPath）",
        en = "java on PATH ($onPath)",
    )

    fun javaPathMacOs(onPath: Any?, javaHomeTool: Any?, home: Any?): Msg = Msg(
        ja = "PATH の java（$onPath。$javaHomeTool が選ぶ JDK は $home）",
        en = "java on PATH ($onPath, which runs the JDK $javaHomeTool picks: $home)",
    )

    val couldNotFindJdk: Msg = Msg(
        ja = "Gradle を動かす JDK を見つけられませんでした（JAVA_HOME も PATH の java もありません）。katachi は JDK $JDK_MIN_MAJOR 以上が要ります。",
        en = "Could not find the JDK that runs Gradle (there is no JAVA_HOME and no java on PATH). katachi needs JDK $JDK_MIN_MAJOR or later.",
    )

    fun couldNotFindJdkMacOs(onPath: Any?, javaHomeTool: Any?): Msg = Msg(
        ja = "Gradle を動かす JDK を見つけられませんでした（シェルに JAVA_HOME が無く、PATH の $onPath が動かす JDK も $javaHomeTool で見つかりません）。" +
            "katachi は JDK $JDK_MIN_MAJOR 以上が要ります。",
        en = "Could not find the JDK that runs Gradle (the shell has no JAVA_HOME, and $javaHomeTool finds no JDK for java on PATH ($onPath) to run). " +
            "katachi needs JDK $JDK_MIN_MAJOR or later.",
    )

    fun invalidJavaHome(javaHome: Any?): Msg = Msg(
        ja = "JAVA_HOME（$javaHome）に bin/java がありません。${GRADLEW} も「JAVA_HOME is set to an invalid directory」で止まります。\n" +
            "    JAVA_HOME を JDK $JDK_MIN_MAJOR 以上のディレクトリに向けるか、unset JAVA_HOME してから、もう一度実行してください。",
        en = "JAVA_HOME ($javaHome) has no bin/java, so ${GRADLEW} stops too (\"JAVA_HOME is set to an invalid directory\").\n" +
            "    Point JAVA_HOME at a JDK $JDK_MIN_MAJOR or later directory, or run unset JAVA_HOME, then run this again.",
    )

    fun couldNotReadVersion(from: Any?): Msg = Msg(
        ja = "Gradle を動かす JDK のバージョンを読めませんでした（$from）。katachi は JDK $JDK_MIN_MAJOR 以上が要ります。",
        en = "Could not read the version of the JDK that runs Gradle ($from). katachi needs JDK $JDK_MIN_MAJOR or later.",
    )

    fun jdkRunsGradleKatachi(jdkMajor: Any?, source: Msg): Msg = Msg(
        ja = "Gradle を動かす JDK が $jdkMajor です（${source.ja}）。katachi は JDK $JDK_MIN_MAJOR 以上が要ります。\n" +
            "    JAVA_HOME を JDK $JDK_MIN_MAJOR 以上に向けるか、org.gradle.java.home（gradle.properties）で JDK $JDK_MIN_MAJOR 以上を\n" +
            "    指定してから、もう一度実行してください。",
        en = "The JDK that runs Gradle is $jdkMajor (${source.en}). katachi needs JDK $JDK_MIN_MAJOR or later.\n" +
            "    Point JAVA_HOME at JDK $JDK_MIN_MAJOR or later, or set org.gradle.java.home in gradle.properties to one,\n" +
            "    then run this again.",
    )

    fun katachiRunsOnJdk(message: Msg, major: Any?, home: Any?, quotedHome: Any?): Msg = Msg(
        ja = "${message.ja}\n" +
            "    katachi は JDK $major（$home）で動いています。Gradle にもこの JDK を使うなら、シェルで export JAVA_HOME=$quotedHome としてから実行し直してください。",
        en = "${message.en}\n" +
            "    katachi runs on JDK $major ($home). To use this JDK for Gradle too, run export JAVA_HOME=$quotedHome in the shell, then run this again.",
    )

    fun gradleSJdk(jdkMajor: Any?, source: Msg): Msg = Msg(
        ja = "Gradle の JDK: $jdkMajor（${source.ja}）",
        en = "Gradle's JDK: $jdkMajor (${source.en})",
    )

    fun toolchainFrom(bestFirst: Any?, bestSecond: Any?): Msg = Msg(
        ja = "$bestFirst（$bestSecond の設定から）",
        en = "$bestFirst (from $bestSecond)",
    )

    fun notWrittenExistingToolchain(oldFirst: Any?, oldSecond: Any?): Msg = Msg(
        ja = "書かない（既存の toolchain は $oldFirst（$oldSecond）で、katachi の要る $JDK_MIN_MAJOR 未満のため使わない。Gradle の JDK を使う）",
        en = "not written (the existing toolchain is $oldFirst ($oldSecond), below the $JDK_MIN_MAJOR katachi needs, so it is not used; Gradle's JDK is used)",
    )

    fun notWrittenSetsToolchain(unknown: Any?): Msg = Msg(
        ja = "書かない（$unknown に toolchain の設定はあるが、N を読み取れなかった。Gradle の JDK を使う）",
        en = "not written ($unknown sets a toolchain but N could not be read; Gradle's JDK is used)",
    )

    val notWrittenProjectSets: Msg = Msg(
        ja = "書かない（プロジェクトに toolchain の設定が無い。Gradle の JDK を使う）",
        en = "not written (the project sets no toolchain; Gradle's JDK is used)",
    )

    fun katachiTooOldGuide(version: Any?, min: Any?): Msg = Msg(
        ja = "katachi $version はこの手順には古すぎます。katachi skill の手順とこのコマンドが作る構成は katachi $min の機能（\"Name\".role { } など）で書いてあるため、$min 以降が必要です。\n" +
            "    $KATACHI_RELEASES_PAGE で $min 以降が出ているかを確かめ、--katachi <version> で指定してやり直してください。",
        en = "katachi $version is too old for these steps. The katachi skill's steps and the setup this command creates are written with katachi $min features (such as \"Name\".role { }), so they need $min or later.\n" +
            "    Check $KATACHI_RELEASES_PAGE for $min or later, and run again with --katachi <version>.",
    )

    fun gradleJavaHome(gradleHome: Any?): Msg = Msg(
        ja = "org.gradle.java.home（$gradleHome）",
        en = "org.gradle.java.home ($gradleHome)",
    )

    fun javaHome(javaHome: Any?): Msg = Msg(
        ja = "JAVA_HOME（$javaHome）",
        en = "JAVA_HOME ($javaHome)",
    )
}
