package me.tbsten.katachi.script.internal

internal object DoctorMessages {
    val theseCommandsNotFound: Msg = Msg(
        ja = "次のコマンドが見つかりません。無くても進めますが、あったほうが確実です:",
        en = "These commands were not found. You can go on without them, but it is safer to have them:",
    )

    val xcodeSelectInstallBrew: Msg = Msg(
        ja = "macOS: xcode-select --install か brew install git / Debian・Ubuntu: sudo apt-get install git / Fedora: sudo dnf install git / Alpine: apk add git / Windows: winget install --id Git.Git",
        en = "macOS: xcode-select --install or brew install git / Debian, Ubuntu: sudo apt-get install git / Fedora: sudo dnf install git / Alpine: apk add git / Windows: winget install --id Git.Git",
    )

    val withoutGitCommandCannot: Msg = Msg(
        ja = "git が無いと Git 管理下かを判定できず、未追跡のファイルの確認も飛ばします。",
        en = "Without git, the command cannot tell whether the project is under Git, and skips the check for untracked files.",
    )

    fun doctorUnknownOption(it: Any?): Msg = Msg(
        ja = "doctor: 知らないオプションです: $it",
        en = "doctor: unknown option: $it",
    )

    fun everythingNeedsAvailableKatachi(scriptVersionCurrent: Any?): Msg = Msg(
        ja = "必要なものはそろっています（katachi $scriptVersionCurrent）。",
        en = "Everything this needs is available (katachi $scriptVersionCurrent).",
    )

    fun somethingNeedsAttention(scriptVersionCurrent: Any?): Msg = Msg(
        ja = "対応が必要なものがあります（katachi $scriptVersionCurrent）。下の [!]・[x] を見てください。",
        en = "Something needs attention (katachi $scriptVersionCurrent). See the [!] and [x] below.",
    )

    val noGradleProjectHere: Msg = Msg(
        ja = "Gradle のプロジェクトのルート（settings.gradle.kts のある場所）ではないため、Kotlin のバージョンは確かめていません。",
        en = "This is not the root of a Gradle project (no settings.gradle.kts here), so the Kotlin version was not checked.",
    )

    fun kotlin(version: Any?, fileUri: Any?, tooOld: Boolean): Msg = if (tooOld) {
        Msg(
            ja = "Kotlin: $version（古すぎます。$fileUri から）",
            en = "Kotlin: $version (too old; from $fileUri )",
        )
    } else {
        Msg(
            ja = "Kotlin: $version（$fileUri から）",
            en = "Kotlin: $version (from $fileUri )",
        )
    }

    fun langMustEnJa(value: Any?): Msg = Msg(
        ja = "--lang は en か ja です（指定されたのは '$value'）。",
        en = "--lang must be en or ja (got '$value').",
    )
}
