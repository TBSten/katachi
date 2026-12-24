package me.tbsten.katachi.test.kotlin

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.dsl.ArchitectureScope
import me.tbsten.katachi.kotlin.KatachiKotlinReferencesNoRuleException
import me.tbsten.katachi.kotlin.KatachiKotlinReferencesUnknownRoleException
import me.tbsten.katachi.kotlin.KotlinReferenceReach
import me.tbsten.katachi.kotlin.KotlinReferencesScope
import me.tbsten.katachi.kotlin.kotlinReferences
import me.tbsten.katachi.test.report.reportForTest

/**
 * `kotlinReferences { }` end to end: the walk, the engine in its own class loader, and the report a reader sees.
 *
 * Every fixture keeps the two sides in one package, so that nothing but resolving a name can tell them apart.
 */
class KotlinReferencesSpec : FreeSpec({
    "deny" - {
        "import の無い同じパッケージの参照も、解決して Role で弾く" {
            val violations = run(VIEW_MODEL_KT to "app/UserViewModel.kt") { deny("data.RepositoryImpl") }

            val failure = violations.filterIsInstance<UnsatisfiedFileConstraint>().single()
            failure.path shouldBe "app/UserViewModel.kt"
            val report = violations.reportForTest()
            report shouldContain "Role: ui.ViewModel / FileConstraint: \"kotlinReferences\""
            report shouldContain "Declaration: app.UserRepositoryImpl (line 6)"
            report shouldContain "app.UserRepositoryImpl (written `UserRepositoryImpl`), declared in app/UserRepositoryImpl.kt"
            report shouldContain "deny(\"data.RepositoryImpl\")"
        }

        "許されている Role への参照は通る" {
            run(VIEW_MODEL_KT to "app/UserViewModel.kt") { deny("domain.Model") }
                .filterIsInstance<UnsatisfiedFileConstraint>().map { it.declaration } shouldBe listOf("app.User")
            run(INTERFACE_ONLY_VIEW_MODEL_KT to "app/UserViewModel.kt") { deny("data.RepositoryImpl") }.shouldBeEmpty()
        }

        "同じ単純名のクラスを、宣言したファイルの Role で見分ける" {
            val violations = kotlinReferencesRun(
                "legacy/User.kt" to "package legacy\n\nclass User",
                "model/User.kt" to "package model\n\nclass User",
                "app/OldScreen.kt" to "package app\n\nimport legacy.User\n\nfun old(user: User) = user",
                "app/NewScreen.kt" to "package app\n\nimport model.User\n\nfun new(user: User) = user",
            ) {
                "Legacy".role { layout { "legacy" / "*.kt".file() } }
                "Model".role { layout { "model" / "*.kt".file() } }
                "Screen".role {
                    layout { "app" / "*.kt".file() }
                    kotlinReferences { deny("Legacy") }
                }
            }

            violations.filterIsInstance<UnsatisfiedFileConstraint>().map { it.path to it.declaration }.distinct() shouldBe
                listOf("app/OldScreen.kt" to "legacy.User")
        }
    }

    "allowOnly" - {
        "並べた Role と自分の Role 以外への参照を弾く" {
            val violations = run(VIEW_MODEL_KT to "app/UserViewModel.kt") { allowOnly("data.Repository", "domain.Model") }

            violations.filterIsInstance<UnsatisfiedFileConstraint>().map { it.declaration } shouldBe listOf("app.UserRepositoryImpl")
            violations.reportForTest() shouldContain "allowOnly(\"data.Repository\", \"domain.Model\")"
        }
    }

    "reach" - {
        "Signatures は本体の中の名前を追わない" {
            run(VIEW_MODEL_KT to "app/UserViewModel.kt", reach = KotlinReferenceReach.Signatures) { deny("data.RepositoryImpl") }
                .shouldBeEmpty()
        }

        "Signatures でも、引数の型に書いた名前は追う" {
            run(SIGNATURE_VIEW_MODEL_KT to "app/UserViewModel.kt", reach = KotlinReferenceReach.Signatures) { deny("data.RepositoryImpl") }
                .filterIsInstance<UnsatisfiedFileConstraint>().map { it.line } shouldBe listOf(3)
        }
    }

    "書き間違い" - {
        "deny も allowOnly も無いブロックは、答えずに例外にする" {
            val cause = run(VIEW_MODEL_KT to "app/UserViewModel.kt") { }.uncheckedCause()

            cause.shouldBeInstanceOf<KatachiKotlinReferencesNoRuleException>().role shouldBe "ui.ViewModel"
            cause.message shouldContain "calls neither deny nor allowOnly"
        }

        "定義に無い Role の名前は、定義にある名前を並べた例外にする" {
            val cause = run(VIEW_MODEL_KT to "app/UserViewModel.kt") { deny("data.RepositoryImpls") }.uncheckedCause()

            val unknown = cause.shouldBeInstanceOf<KatachiKotlinReferencesUnknownRoleException>()
            unknown.unknown shouldBe listOf("data.RepositoryImpls")
            unknown.known shouldBe listOf("Root", "ui.ViewModel", "data.Repository", "data.RepositoryImpl", "domain.Model")
        }
    }
})

private fun List<Violation>.uncheckedCause(): Throwable? = filterIsInstance<UncheckedFileConstraint>().single().cause

private fun run(
    viewModel: Pair<String, String>,
    reach: KotlinReferenceReach = KotlinReferenceReach.Bodies,
    rule: KotlinReferencesScope.() -> Unit,
): List<Violation> = kotlinReferencesRun(
    viewModel.second to viewModel.first,
    "app/UserRepository.kt" to "package app\n\ninterface UserRepository {\n    fun load(): List<User>\n}",
    "app/UserRepositoryImpl.kt" to "package app\n\nclass UserRepositoryImpl : UserRepository {\n    override fun load(): List<User> = emptyList()\n}",
    "app/User.kt" to "package app\n\nclass User(val name: String)",
    definition = layeredApp(reach, rule),
)

private fun layeredApp(reach: KotlinReferenceReach, rule: KotlinReferencesScope.() -> Unit): ArchitectureScope.() -> Unit = {
    "ui".group {
        "ViewModel".role {
            layout { "app" / "*ViewModel.kt".file() }
            kotlinReferences(reach = reach, block = rule)
        }
    }
    "data".group {
        "Repository".role { layout { "app" / "*Repository.kt".file() } }
        "RepositoryImpl".role { layout { "app" / "*RepositoryImpl.kt".file() } }
    }
    "domain".group {
        "Model".role { layout { "app" / "User.kt".file() } }
    }
}

// Line 6 creates the implementation by a name nothing imports: the two files share a package.
private val VIEW_MODEL_KT: String = """
    package app

    class UserViewModel {
        private val repository: UserRepository
            get() =
                UserRepositoryImpl()

        fun names(): List<String> = repository.load().map { user: User -> user.name }
    }
""".trimIndent()

private val INTERFACE_ONLY_VIEW_MODEL_KT: String = """
    package app

    class UserViewModel(private val repository: UserRepository) {
        fun count(): Int = repository.load().size
    }
""".trimIndent()

private val SIGNATURE_VIEW_MODEL_KT: String = """
    package app

    class UserViewModel(private val repository: UserRepositoryImpl) {
        fun count(): Int = UserRepositoryImpl().load().size
    }
""".trimIndent()
