package me.tbsten.katachi.test.architecture

// Only the paths that roles in more than one file read. A module's own path is a private const in
// the role that lays it out, so adding a module does not touch this file.

const val KATACHI_MAIN_PACKAGE: String = "me/tbsten/katachi"

const val ARCHITECTURE_TEST_PACKAGE: String = "me/tbsten/katachi/test/architecture"

/** [ARCHITECTURE_TEST_PACKAGE] as a package name, for katachi-konsist's `katachiDefinition`. */
const val ARCHITECTURE_TEST_ROOT_PACKAGE: String = "me.tbsten.katachi.test.architecture"
