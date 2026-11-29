package me.tbsten.katachi.test.dsl

import me.tbsten.katachi.dsl.FileConstraintRange

/**
 * `fileConstraint(scope = FileConstraintRange.DirectOnly)`: a constraint that covers only what its own directory
 * declares directly, not what the directories below it declare.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.dsl` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまう。
 */

/** The `kotlin` source directory, written out so that this spec needs no module package. */
internal const val FILE_CONSTRAINT_DIRECT_ONLY_KOTLIN_DIRECTORY: String = "kotlin"
