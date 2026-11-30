package me.tbsten.katachi.test.architecture.docs

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents
import me.tbsten.katachi.test.architecture.processor.reviewlevel.ReviewLevel
import me.tbsten.katachi.test.architecture.processor.reviewlevel.reviewLevel

fun DeclarationContainerScope.samples() = "Samples".role {
    title = "サンプル"
    summary = "利用者向けのサンプルプロジェクト。独立したビルドなので、ここでは中を見ない"
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.Sample)
    reviewLevel = ReviewLevel.Required
    layout {
        "sample".ignore()
    }
}
