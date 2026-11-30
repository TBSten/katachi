package me.tbsten.katachi.test.architecture.docs

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.docs.docsite.docSiteGroup
import me.tbsten.katachi.test.architecture.processor.reviewlevel.ReviewLevel
import me.tbsten.katachi.test.architecture.processor.reviewlevel.reviewLevel

fun DeclarationContainerScope.docsGroup() = "Docs".group {
    title = "ドキュメント"
    // A change to the docs alone needs no review (katachiReviewLevel). Roles holding code set it back to Required.
    reviewLevel = ReviewLevel.Skip

    docSiteGroup()
    internalDocs()
    projectDocument()
    samples()
}
