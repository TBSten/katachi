package me.tbsten.katachi.test.check

import me.tbsten.katachi.dsl.DeclarationSite

/**
 * What the two constraint blocks actually print.
 *
 * Snapshots rather than `shouldContain`, because the shape of a block is the thing: an agent
 * greps `^\[` and reads what hangs under it, so a line gained, lost or reordered is a change
 * to the format whether or not any single assertion noticed.
 *
 * Every declaration site here is passed explicitly. A captured one would be this file's own
 * line number, and a snapshot that has to be re-typed every time a case moves is a snapshot
 * nobody keeps honest.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.check` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまう。
 */

/** The site every snapshot below points at, so the expected text can be written out. */
internal val DECLARED_AT: DeclarationSite = DeclarationSite("ProjectArchitecture.kt", 61)
