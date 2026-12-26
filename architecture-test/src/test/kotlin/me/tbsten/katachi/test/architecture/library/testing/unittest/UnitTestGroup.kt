package me.tbsten.katachi.test.architecture.library.testing.unittest

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.processor.reviewlevel.ReviewLevel
import me.tbsten.katachi.test.architecture.processor.reviewlevel.reviewLevel

fun DeclarationContainerScope.unitTestGroup() = "UnitTest".group {
    title = "ユニットテスト"
    // Tests alone change no behaviour for a user, and a split or a move of them is the biggest diff a reviewer is asked to read for the least return (KATACHI-518).
    reviewLevel = ReviewLevel.Skip
    description = """
        テストは層で分けていません。テストは何を import してもよいので、層で分けても強制する向きが無く、置き間違えるファイルも出ないためです。
        実在する境目は Spec（`*Spec.kt`）とその足場なので名前で切っています。
    """.trimIndent()

    spec()
    testingSupport()
}
