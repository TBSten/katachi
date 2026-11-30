package me.tbsten.katachi.test.architecture.devsupport.versioncontrol

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.git() = "Git".role {
    title = "Git 設定"
    summary = "バージョン管理の設定ファイル"
    example(".gitignore", "生成物と手元の設定を管理対象から外す")
    example(".gitattributes", "Windows 用 .cmd の改行を CRLF に固定する")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        ".gitignore".file()
        ".gitattributes".file()
    }
}
