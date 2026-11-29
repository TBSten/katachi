package me.tbsten.katachi.test.architecture.docs.docsite

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.dokka() = "Dokka".role {
    title = "API リファレンス"
    summary = "ドキュメントサイトがそのまま配る public/ と、Dokka が書き出す API リファレンス（git には入らない）"
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.Docs)
    layout {
        // Served as they are, and `docs/public/<lang>/api-docs/` is where Dokka writes its output, so what is inside is not listed.
        "docs" / "public".ignore()
    }
}
