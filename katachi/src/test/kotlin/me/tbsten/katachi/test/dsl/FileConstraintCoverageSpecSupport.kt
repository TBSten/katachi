package me.tbsten.katachi.test.dsl

/**
 * Which files a constraint turned out to be about, and which path a report opens with.
 *
 * Where a constraint was written is [FileConstraintDeclarationSpec]'s.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.dsl` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまう。
 */

/** The `kotlin` source directory, written out so that this spec needs no module package. */
internal const val FILE_CONSTRAINT_COVERAGE_KOTLIN_DIRECTORY: String = "kotlin"
