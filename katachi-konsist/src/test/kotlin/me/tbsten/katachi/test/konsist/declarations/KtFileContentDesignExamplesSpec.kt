package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.konsist.declarations.ktFileContent

class KtFileContentDesignExamplesSpec : FreeSpec({
    "要点の ViewModel" {
        val violations = ktFileContentRun(
            "feature/home/HomeViewModel.kt" to """
                package com.example.feature.home

                import androidx.lifecycle.ViewModel
                import com.example.domain.GetUser
                import dagger.hilt.android.lifecycle.HiltViewModel
                import kotlinx.coroutines.flow.MutableStateFlow
                import kotlinx.coroutines.flow.StateFlow

                @HiltViewModel
                class HomeViewModel(private val getUser: GetUser) : ViewModel() {
                    private val state = MutableStateFlow(HomeUiState())
                    val uiState: StateFlow<HomeUiState> = state
                    fun onRefresh() {}
                    private fun load() {}
                }
            """.trimIndent() + "\n",
            "feature/settings/SettingsViewModel.kt" to """
                package com.example.feature.settings

                import android.content.Context
                import androidx.lifecycle.ViewModel
                import dagger.hilt.android.lifecycle.HiltViewModel
                import kotlinx.coroutines.flow.StateFlow

                @HiltViewModel
                class SettingsViewModel(private val context: Context) : ViewModel() {
                    val uiState: StateFlow<SettingsUiState> = TODO()
                    var isLoading = false
                    fun onSave(): Int = 1
                }
            """.trimIndent() + "\n",
            paths = { "feature" / capture("feature") / "*ViewModel".ktFile() },
        ) {
            ktFileContent {
                `package`("com.example.feature.**")

                `import`("kotlin.**")
                `import`("kotlinx.coroutines.**")
                `import`("androidx.**")
                `import`("com.example.domain.**")
                `import`("dagger.hilt.**")
                `import`("javax.inject.**")

                required(annotated("HiltViewModel"), public, `class`, fileName).superclass("ViewModel") {
                        required(public, `val`, "uiState").type("StateFlow<${fileName.replace("ViewModel", "UiState")}>")
                        allow(public, `fun`, "on*")().returns("Unit")
                        allow(private, anythingElse)
                    }
            }
        }

        violations.unsatisfiedLines() shouldBe listOf(
            "feature/settings/SettingsViewModel.kt: import android.content.Context (line 3) | " +
                "Not allowed: not in the allowed imports (kotlin.**, kotlinx.coroutines.**, androidx.**, com.example.domain.**, dagger.hilt.**, javax.inject.**)",
            "feature/settings/SettingsViewModel.kt: SettingsViewModel.isLoading (line 11) | " +
                "Not allowed: var isLoading in class SettingsViewModel",
            "feature/settings/SettingsViewModel.kt: SettingsViewModel.onSave (line 12) | " +
                "Not allowed: fun onSave(): Int in class SettingsViewModel",
        )
    }

    "UseCase: interface と Default の実装、メンバ" {
        val violations = ktFileContentRun(
            "core/domain/GetUserUseCase.kt" to """
                package com.example.domain

                interface GetUserUseCase {
                    operator fun invoke(): User
                }

                class DefaultGetUserUseCase(private val repository: UserRepository) : GetUserUseCase {
                    override fun invoke(): User = repository.get()
                }
            """.trimIndent() + "\n",
            "core/domain/SaveUserUseCase.kt" to """
                package com.example.domain

                interface SaveUserUseCase {
                    fun invoke()
                }

                class SaveUserUseCaseImpl : SaveUserUseCase {
                    override fun invoke() {}
                }
            """.trimIndent() + "\n",
            paths = { "core/domain" / "*UseCase".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                required(`interface`, fileName) {
                    required(operator, `fun`, "invoke")
                }
                required(`class`, "Default$fileName").superclass(fileName) {
                    required(override, `fun`, "invoke")
                    allow(private, anythingElse)
                }
            }
        }

        violations.unsatisfiedLines() shouldBe listOf(
            "core/domain/SaveUserUseCase.kt: SaveUserUseCase.invoke (line 4) | Not allowed: fun invoke() in interface SaveUserUseCase | " +
                "Expected: operator fun invoke(...) | Differs in: modifiers (missing: operator)",
            "core/domain/SaveUserUseCase.kt: SaveUserUseCaseImpl (line 7) | Not allowed: class SaveUserUseCaseImpl : SaveUserUseCase",
            "core/domain/SaveUserUseCase.kt: DefaultSaveUserUseCase | Missing: class DefaultSaveUserUseCase : SaveUserUseCase",
        )
    }

    "UiState: data class で、val だけを置く" {
        val violations = ktFileContentRun(
            "ui/HomeUiState.kt" to "package com.example\n\ndata class HomeUiState(val items: List<String> = emptyList())\n",
            "ui/SettingsUiState.kt" to "package com.example\n\ndata class SettingsUiState(var dark: Boolean) {\n    fun toggle() = copy(dark = !dark)\n}\n",
            paths = { "ui" / "*UiState".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                required(data, `class`, fileName) {
                    allow(`val`, "*")
                }
            }
        }

        violations.unsatisfiedLines() shouldBe listOf(
            "ui/SettingsUiState.kt: SettingsUiState.dark (line 3) | Not allowed: var dark: Boolean in data class SettingsUiState",
            "ui/SettingsUiState.kt: SettingsUiState.toggle (line 4) | Not allowed: fun toggle() in data class SettingsUiState",
        )
    }

    "import を縛る: 後ろの層を import しない（katachi 自身の規則。package と宣言は問わない）" {
        val violations = ktFileContentRun(
            "src/Check.kt" to "package me.tbsten.katachi.check\n\nimport me.tbsten.katachi.dsl.Role\n\nclass Check\nfun anything() {}\n",
            "src/Leak.kt" to "package me.tbsten.katachi.check\n\nimport me.tbsten.katachi.docs.Page\nimport me.tbsten.katachi.template.Template\n\nclass Leak\n",
            paths = { "src" / "*".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                `import`("**")
                not.`import`("me.tbsten.katachi.docs.**")
                not.`import`("me.tbsten.katachi.template.**")
                allow(anythingElse)
            }
        }

        violations.unsatisfiedLines() shouldBe listOf(
            "src/Leak.kt: import me.tbsten.katachi.docs.Page (line 3) | " +
                "Not allowed: import me.tbsten.katachi.docs.Page | Prohibited by: not import me.tbsten.katachi.docs.**",
            "src/Leak.kt: import me.tbsten.katachi.template.Template (line 4) | " +
                "Not allowed: import me.tbsten.katachi.template.Template | Prohibited by: not import me.tbsten.katachi.template.**",
        )
    }

    "宣言を縛る: (class or interface) と利用者の拡張（package と import は問わない）" {
        val violations = ktFileContentRun(
            "src/Home.kt" to "package com.example\n\nimport anything.At.All\n\ninterface Home\n",
            "src/Settings.kt" to "package com.example\n\nobject Settings\n",
            paths = { "src" / "*".ktFile() },
        ) {
            ktFileContent {
                `package`("**")
                `import`("**")
                allow(ktFileContentDesignExamplesClassOrInterface, fileName)
            }
        }

        violations.unsatisfiedLines() shouldBe listOf(
            "src/Settings.kt: Settings (line 3) | Not allowed: object Settings | Expected: (class or interface) Settings | " +
                "Differs in: kind (is object, expected class or interface)",
        )
    }
})
