
@file:OptIn(InternalKatachiApi::class)
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.test.report.reportForTest
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

/**
 * What a file that breaks `ktFileContent { }` reads as in the report, whole: the seven shapes of
 * impl-spec 6.2 (design.md "4. 落ちたときの見え方"), with every line katachi writes.
 *
 * The lines of the rules are captured where they are written (`site = DeclarationSite.capture()`
 * on the same line), since `ktFileContent { }` takes them from the call stack.
 */
class KtFileContentReportSpec : FreeSpec({
    "(1) 余計な宣言と (5) 足りない宣言" {
        var block: DeclarationSite? = null
        var defaultLine: DeclarationSite? = null
        val violations = ktFileContentRun(
            "core/domain/GetUserUseCase.kt" to
                "package com.example.domain\n\ninterface GetUserUseCase\n\nclass GetUserUseCaseImpl : GetUserUseCase\n",
            paths = { "core/domain" / "*UseCase".ktFile() },
        ) {
            block = DeclarationSite.capture(); ktFileContent {
                `package`("**")
                required(`interface`, fileName)
                defaultLine = DeclarationSite.capture(); required(`class`, "Default$fileName").superclass(fileName)
            }
        }

        violations.reportForTest() shouldBe """
            Katachi check failed: 2 violations (FileConstraint: 2)

            [UnsatisfiedFileConstraint] core/domain/GetUserUseCase.kt
              Role: Screen / FileConstraint: "ktFileContent"
              Declaration: GetUserUseCaseImpl (line 5)
              Not allowed: class GetUserUseCaseImpl : GetUserUseCase
              Allowed here:
                interface GetUserUseCase
                class DefaultGetUserUseCase : GetUserUseCase  (missing)
              Declared at: $block

              How to fix:
                - Rename it to DefaultGetUserUseCase
                - Move it to a file of another role
                - Allow it in ktFileContent { } at $block:
                    allow(`class`, "GetUserUseCaseImpl")

            [UnsatisfiedFileConstraint] core/domain/GetUserUseCase.kt
              Role: Screen / FileConstraint: "ktFileContent"
              Declaration: DefaultGetUserUseCase
              Missing: class DefaultGetUserUseCase : GetUserUseCase
              Declared at: $defaultLine

              How to fix:
                - Declare it in this file
                - If some files do not need it, write allow(...) in place of required(...) at $defaultLine
        """.trimIndent()
    }

    "(2) 禁止の行に当たった宣言" {
        var prohibited: DeclarationSite? = null
        val violations = ktFileContentRun(
            "src/Foo.kt" to "package com.example\n\nclass Foo\n\nclass FooImpl\n",
            paths = { "src" / "*".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                allow(`class`, "*")
                prohibited = DeclarationSite.capture(); not.allow(`class`, "*Impl")
            }
        }

        violations.reportForTest() shouldBe """
            Katachi check failed: 1 violation (FileConstraint: 1)

            [UnsatisfiedFileConstraint] src/Foo.kt
              Role: Screen / FileConstraint: "ktFileContent"
              Declaration: FooImpl (line 5)
              Not allowed: class FooImpl
              Prohibited by: not class *Impl
              Declared at: $prohibited

              How to fix:
                - Remove it or rename it
                - If it is fine here, exclude it from the prohibited line at $prohibited:
                    .except("FooImpl")
        """.trimIndent()
    }

    "(3) 許されていない import と、禁止の行に当たった import" {
        var block: DeclarationSite? = null
        var prohibited: DeclarationSite? = null
        val violations = ktFileContentRun(
            "feature/home/HomeViewModel.kt" to """
                package com.example.feature.home

                import android.content.Context
                import com.example.domain.GetUser
                import com.example.feature.settings.SettingsRepository

                class HomeViewModel
            """.trimIndent() + "\n",
            paths = { "feature" / capture("feature") / "*ViewModel".ktFile() },
        ) {
            block = DeclarationSite.capture(); ktFileContent {
                `package`("**")
                `import`("kotlin.**")
                `import`("com.example.**")
                prohibited = DeclarationSite.capture(); not.`import`("com.example.feature.**")
                    .except("com.example.feature.${captureValue("feature")}.**")
                allow(anythingElse)
            }
        }

        violations.reportForTest() shouldBe """
            Katachi check failed: 2 violations (FileConstraint: 2)

            [UnsatisfiedFileConstraint] feature/home/HomeViewModel.kt
              Role: Screen / FileConstraint: "ktFileContent"
              Declaration: import android.content.Context (line 3)
              Not allowed: not in the allowed imports (kotlin.**, com.example.**)
              Declared at: $block

              How to fix:
                - Remove the import and receive what it needs from outside
                - Allow it in ktFileContent { } at $block:
                    `import`("android.content.Context")

            [UnsatisfiedFileConstraint] feature/home/HomeViewModel.kt
              Role: Screen / FileConstraint: "ktFileContent"
              Declaration: import com.example.feature.settings.SettingsRepository (line 5)
              Not allowed: import com.example.feature.settings.SettingsRepository
              Prohibited by: not import com.example.feature.** except com.example.feature.home.**
              Declared at: $prohibited

              How to fix:
                - Remove the import and receive what it needs from outside
                - If this import is fine, exclude it from the prohibited line at $prohibited:
                    .except("com.example.feature.settings.SettingsRepository")
        """.trimIndent()
    }
})
