package me.tbsten.katachi.test.report

import java.io.File
import me.tbsten.katachi.check.AmbiguousLayout
import me.tbsten.katachi.check.CaptureMismatch
import me.tbsten.katachi.check.CaptureOccurrence
import me.tbsten.katachi.check.LayoutClaim
import me.tbsten.katachi.check.MissingFile
import me.tbsten.katachi.check.NearbyLocation
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.StaleBaselineEntry
import me.tbsten.katachi.check.SymlinkMismatch
import me.tbsten.katachi.check.SymlinkMismatchFound
import me.tbsten.katachi.check.UncheckedCheck
import me.tbsten.katachi.check.UncheckedDirectory
import me.tbsten.katachi.check.UncheckedDirectoryReason
import me.tbsten.katachi.check.UncheckedFile
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UncheckedFileConstraintReason
import me.tbsten.katachi.check.UnexpectedDirectory
import me.tbsten.katachi.check.UnexpectedFile
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.ViolationDetail
import me.tbsten.katachi.check.ViolationKind
import me.tbsten.katachi.check.internal.HidingIgnore
import me.tbsten.katachi.check.internal.IgnoredLayout
import me.tbsten.katachi.check.internal.MissingDescription
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.test.check.architectureOf

/** Two roles the fake violations are about. */
internal class SarifRoles {
    private val architecture = architectureOf {
        "domain".group {
            "UseCase".role { layout { "core/domain/src/main/kotlin/com/example/domain" { "*UseCase".ktFile() } } }
            "Repository".role { layout { "core/data" { anyFile() } } }
        }
    }
    val useCase: Role = architecture.allRoles.single { it.name == "UseCase" }
    val repository: Role = architecture.allRoles.single { it.name == "Repository" }
}

/** A violation from a check outside katachi, with and without details. */
internal class ForeignSarifViolation(
    override val path: String,
    override val label: String,
    override val details: List<ViolationDetail> = emptyList(),
    override val kind: ViolationKind = ViolationKind.FileConstraint,
    override val severity: Severity = Severity.Error,
) : Violation

/**
 * One violation of every type katachi writes, plus two from outside: the list the golden holds.
 * In the order `assertWith` would hand them over -- by kind, `Failed` last.
 */
internal fun everyKindOfViolation(roles: SarifRoles = SarifRoles()): List<Violation> {
    val useCaseSite = DeclarationSite("UseCaseRole.kt", 16)
    val repositorySite = DeclarationSite("RepositoryRole.kt", 9)
    return listOf(
        UnexpectedFile(
            path = "app/src/main/kotlin/com/example/Helper.kt",
            nearby = listOf(NearbyLocation(roles.useCase, "core/domain/src/main/kotlin/com/example/domain", "*UseCase.kt")),
        ),
        UnexpectedDirectory(path = "legacy"),
        CaptureMismatch(
            path = "feature/home/src/main/kotlin/com/example/feature/settings/HomeScreen.kt",
            role = roles.useCase,
            declaredAt = useCaseSite,
            pattern = "feature/\${feature}/src/main/kotlin/com/example/feature/\${feature}/<feature.pascalCase>Screen.kt",
            occurrences = listOf(
                CaptureOccurrence(name = "feature", transform = null, level = 1, value = "home", expected = null),
                CaptureOccurrence(name = "feature", transform = null, level = 7, value = "settings", expected = "home"),
                CaptureOccurrence(name = "feature", transform = "pascalCase", level = 8, value = "Home", expected = "Home"),
            ),
            expectedPath = "feature/home/src/main/kotlin/com/example/feature/home/HomeScreen.kt",
        ),
        SymlinkMismatch(
            path = "docs/CLAUDE.md",
            role = roles.repository,
            declaredAt = repositorySite,
            found = SymlinkMismatchFound.OtherTarget,
            expectedTarget = "docs/AGENTS.md",
            actualTarget = "AGENTS.md",
        ),
        MissingFile(
            path = "core/domain/src/main/kotlin/com/example/domain/GetOrderUseCase.kt",
            role = roles.useCase,
            declaredAt = useCaseSite,
        ),
        UnsatisfiedFileConstraint(
            path = "core/domain/src/main/kotlin/com/example/domain/GetUserUseCase.kt",
            declaration = "GetUserUseCase",
            line = 7,
            role = roles.useCase,
            constraintName = "外から使えること",
            layoutPath = "core/domain",
            declaredAt = useCaseSite,
        ),
        ForeignSarifViolation(
            path = "app/src/main/kotlin/com/example/Broken.kt",
            label = "TodoRule",
            details = listOf(ViolationDetail("Rule", "TODO"), ViolationDetail("Line", "12")),
        ),
        ForeignSarifViolation(path = "app/src/main/kotlin/com/example/Broken.kt", label = "BareRule", severity = Severity.Warning),
        StaleBaselineEntry(
            path = "legacy/Old.kt",
            check = "me.tbsten.katachi.check.LayoutCheck",
            rule = "UnexpectedFile",
            allowed = 2,
            found = 0,
            baselinePath = "katachi-baseline.json",
        ),
        AmbiguousLayout(
            path = "core/domain/src/main/kotlin/com/example/domain/Shared.kt",
            claims = listOf(LayoutClaim(roles.useCase, useCaseSite), LayoutClaim(roles.repository, repositorySite)),
            overlappingFiles = listOf("core/domain/src/main/kotlin/com/example/domain/Shared.kt"),
        ),
        IgnoredLayout(
            path = "core/data/build/generated/*Repository.kt",
            role = roles.repository,
            declaredAt = repositorySite,
            hiddenBy = listOf(
                HidingIgnore(path = "**/build", role = roles.useCase, declaredAt = useCaseSite, gradleModule = null),
                HidingIgnore(path = "core/data/build", role = roles.repository, declaredAt = ARCHITECTURE_SITE, gradleModule = ":core:data"),
            ),
        ),
        MissingDescription(
            path = "core/data",
            role = roles.repository,
            otherPlaces = listOf("feature/cart/data"),
            declaredAt = repositorySite,
        ),
        UncheckedFile(path = "app/src/main/kotlin/com/example/Broken.kt", cause = IllegalStateException("unreadable")),
        UncheckedDirectory(
            path = "build",
            reason = UncheckedDirectoryReason.NotWalked,
            cause = java.io.IOException("Permission denied"),
        ),
        UncheckedCheck(check = "com.example.TodoCheck", cause = IllegalStateException("broken check")),
        UncheckedFileConstraint(
            path = "core/data",
            reason = UncheckedFileConstraintReason.NotEvaluated,
            role = roles.repository,
            constraintName = null,
            layoutPath = null,
            declaredAt = repositorySite,
            cause = null,
        ),
    )
}

/** The golden directory, found from wherever the test happens to be run. */
internal fun sarifGoldenDirectory(): File {
    val fromModule = File("src/test/resources/sarif/golden")
    return if (fromModule.isDirectory) fromModule else File("katachi/src/test/resources/sarif/golden")
}

/** Whether this run was asked to rewrite the goldens: `-Dkatachi.golden.update=true`. */
internal fun updatingGoldens(): Boolean = System.getProperty("katachi.golden.update").equals("true", ignoreCase = true)

/** The text of the golden [name], or `null` when it has not been written yet. */
internal fun goldenText(name: String): String? =
    sarifGoldenDirectory().resolve(name).takeIf { it.isFile }?.readText(Charsets.UTF_8)

/** Compares [actual] with the golden [name], or rewrites the golden when asked to. */
internal fun checkGolden(name: String, actual: String) {
    val file = sarifGoldenDirectory().resolve(name)
    if (updatingGoldens()) {
        file.parentFile.mkdirs()
        file.writeText(actual, Charsets.UTF_8)
        return
    }
    val expected = goldenText(name)
        ?: throw AssertionError("No golden at ${file.path}. Run `./gradlew :katachi:test -Dkatachi.golden.update=true` once to write it.")
    if (expected != actual) {
        throw AssertionError(
            "SARIF differs from golden ${file.path}. Re-run with -Dkatachi.golden.update=true if the change is intended.\n" +
                "--- expected\n$expected\n--- actual\n$actual",
        )
    }
}
