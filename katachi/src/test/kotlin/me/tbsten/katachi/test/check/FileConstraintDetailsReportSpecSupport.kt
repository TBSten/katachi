package me.tbsten.katachi.test.check

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraint

/**
 * What the details a constraint attaches to a failure print as: the `<label>: <text>` lines, the
 * allowed list, `Declared at:` pointing at the rule's own line, and the constraint's `How to fix:`.
 *
 * The blocks without any of them are [FileConstraintReportSpec]'s, unchanged -- that spec passing
 * as it was is what says a constraint that says nothing still prints exactly what it used to.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.check` にしてはいけない。
 * captureDeclarationSite() がライブラリ自身のフレームとして読み飛ばしてしまう。
 */

/** Where the constraint as a whole is declared. */
internal val FILE_CONSTRAINT_DETAILS_REPORT_CONSTRAINT_SITE: DeclarationSite = DeclarationSite("UseCaseRole.kt", 12)

/**
 * One role with one constraint over the Kotlin files of `core/domain`, written on the role so it
 * has no layout path of its own.
 */
internal fun useCaseArchitecture(check: FileConstraint): Architecture = architectureOf {
    "domain".group {
        "UseCase".role {
            fileConstraint(name = "ktFileContent", declaredAt = FILE_CONSTRAINT_DETAILS_REPORT_CONSTRAINT_SITE, check = check)
            layout { "core/domain" { "*.kt".file() } }
        }
    }
}
