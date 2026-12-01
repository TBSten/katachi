package me.tbsten.katachi.test.report

import me.tbsten.katachi.check.MissingFile
import me.tbsten.katachi.check.UncheckedCheck
import me.tbsten.katachi.dsl.DeclarationSite

internal val tree = sarifRepository()

internal val roles = SarifRoles()

internal val useCaseSite = DeclarationSite("UseCaseRole.kt", 16)

internal val missing = MissingFile("core/domain/src/main/kotlin/com/example/domain/GetOrderUseCase.kt", roles.useCase, useCaseSite)

internal val uncheckedCheck = UncheckedCheck("com.example.TodoCheck", IllegalStateException("broken"))
