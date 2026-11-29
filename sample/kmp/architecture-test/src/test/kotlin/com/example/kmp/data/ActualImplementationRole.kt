@file:OptIn(ExperimentalKatachiApi::class)

package com.example.kmp.data

import com.example.kmp.allowedContents
import com.example.kmp.forbiddenContents
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent

fun DeclarationContainerScope.actualImplementation() = "ActualImplementation".role {
    title = "Actual implementation"
    summary = "The :data module's platform package. The actual implementations in androidMain / iosMain"
    description = """
        The `actual` that each platform supplies for an ExpectDeclaration: one file in
        `androidMain` and one in `iosMain`, in the same package
        (`com.example.kmp.data.platform`) as the `expect` for it to compile. The package is part
        of the shape of this role.

        The two lines of the layout differ only in the source set name. `"<name>".sourceSet`
        just points at `src/<name>`, which is exactly what a KMP source set is. The `.android` /
        `.ios` in the file names are a convention, not a Kotlin requirement, but once they are
        written in the pattern here they become a rule of this project.

        Both source sets are one role: an Android `actual` and an iOS `actual` are the same kind
        of file, the platform's answer to the same `expect`. Only the location differs.

        A caveat: the iOS `actual` is not compiled on CI, because none of the tasks CI runs
        touches a Kotlin/Native build (the reason is in `app/ios/README.md`). And every line of
        this role's layout is a wildcard, so even if the whole `iosMain` side were forgotten,
        katachi would not report `[MissingFile]`. Only the compiler can check that expect and
        actual match, and that compiler does not run on CI; that is the hole here.
    """.trimIndent()
    allowedContents = """
        - The `actual` of an `expect` declared in commonMain, calling the platform API
    """.trimIndent()
    forbiddenContents = """
        - A declaration with no `expect` in commonMain. The common side cannot see it
        - Anything about UI. This sample has no platform difference around screens at all
    """.trimIndent()
    example("PlatformInfo.android.kt", "The actual for Android")
    example("PlatformInfo.ios.kt", "The actual for iOS")
    layout {
        "data" {
            "androidMain".sourceSet / kotlin / "com/example/kmp/data" / "platform" / "*.android".ktFile()
            "iosMain".sourceSet / kotlin / "com/example/kmp/data" / "platform" / "*.ios".ktFile()
        }
    }
    // Nothing but `actual` declarations, in the same package as the `expect`: the two do not
    // pair up otherwise. Whether every `expect` has its `actual` is still the compiler's to say.
    // No import line: `platformName()` needs none, so an import fails until a line is written for
    // it, such as `import`("platform.UIKit.**") for an iOS `actual` that reads the device.
    ktFileContent {
        `package`("com.example.kmp.data.platform")

        allow(actual, anythingElse)
    }
}
