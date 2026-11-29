package me.tbsten.katachi.test.check.baseline

import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.Role
import me.tbsten.katachi.test.check.architectureOf

private val role: Role = architectureOf { "domain".group { "UseCase".role { } } }.allRoles.single()

internal fun unsatisfied(
    path: String = "core/Helper.kt",
    line: Int? = 3,
    declaration: String? = "Helper",
    constraint: String? = "is public",
): UnsatisfiedFileConstraint = UnsatisfiedFileConstraint(
    path = path,
    declaration = declaration,
    line = line,
    role = role,
    constraintName = constraint,
    layoutPath = null,
    declaredAt = DeclarationSite("UseCaseRole.kt", 12),
)
