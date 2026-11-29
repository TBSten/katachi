package me.tbsten.katachi.konsist.katachi.internal

import me.tbsten.katachi.konsist.katachi.KatachiInvalidDefinitionArgumentException.Problem

private val PACKAGE = Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*")
private val DIRECTORY = Regex("[^/\\\\*\\s][^\\\\*\\s]*")
private val FILE_NAME = Regex("[A-Za-z0-9_*]+")

// Each check adds a problem rather than throwing, so a caller reports every bad argument in one exception.

internal fun MutableList<Problem>.checkPackage(argument: String, value: String) =
    check(argument, value, PACKAGE, "a package name such as com.example")

internal fun MutableList<Problem>.checkDirectory(argument: String, value: String) =
    check(argument, value, DIRECTORY, "a relative directory such as architecture-test")

internal fun MutableList<Problem>.checkFileName(argument: String, value: String) =
    check(argument, value, FILE_NAME, "a file name without .kt, such as *Group")

private fun MutableList<Problem>.check(argument: String, value: String, shape: Regex, expected: String) {
    if (!shape.matches(value) || ".." in value) add(Problem(argument, value, expected))
}
