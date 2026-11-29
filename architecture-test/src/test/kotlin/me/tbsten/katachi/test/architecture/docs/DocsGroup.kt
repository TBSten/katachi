package me.tbsten.katachi.test.architecture.docs

import me.tbsten.katachi.automerge.autoMerge
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.docs.docsite.docSiteGroup

fun DeclarationContainerScope.docsGroup() = "Docs".group {
    title = "ドキュメント"
    // A change to the docs alone needs no review (katachiAutoMerge). Roles holding code turn it off.
    autoMerge = true

    docSiteGroup()
    internalDocs()
    projectDocument()
    samples()
}
