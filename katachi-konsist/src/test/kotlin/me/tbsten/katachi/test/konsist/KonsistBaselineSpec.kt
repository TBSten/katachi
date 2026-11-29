
@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konsist

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.konsist.konsist

/**
 * What a baseline recorded over `konsist { }` holds back once the project changes: a rejection
 * is recorded under its declaration's name, so that name has to tell apart what a change can
 * swap — a fixed rejection in one class and a new one of the same name in another.
 */
class KonsistBaselineSpec : FreeSpec({
    "宣言名で baseline の記録が分かれる" - {
        "User.id を記録したあと User.id を直して Order.id を var にすると失敗する" {
            val failure = recordThenBreak(
                before = MODELS_WITH_VAR_USER_ID,
                after = MODELS_WITH_VAR_ORDER_ID,
                recorded = "User.id",
            ) {
                properties().mustNot { it.isVar }
            }

            failure.rejectedDeclarations() shouldContainExactly listOf("Order.id")
        }

        "入れ子の HomeScreen.State を記録したあと DetailScreen.State を internal にすると失敗する" {
            val failure = recordThenBreak(
                before = SCREENS_WITH_INTERNAL_HOME_STATE,
                after = SCREENS_WITH_INTERNAL_DETAIL_STATE,
                recorded = "HomeScreen.State",
            ) {
                classes().mustNot { it.hasInternalModifier }
            }

            failure.rejectedDeclarations() shouldContainExactly listOf("DetailScreen.State")
        }

        "String.toDto を記録したあと String.toDto を直して Int.toDto を足すと失敗する" {
            val failure = recordThenBreak(
                before = "package com.example\n\nfun String.toDto(): Int = 1\n",
                after = "package com.example\n\nfun Int.toDto(): Int = 1\n",
                recorded = "String.toDto",
            ) {
                functions().mustNot { it.isExtension }
            }

            failure.rejectedDeclarations() shouldContainExactly listOf("Int.toDto")
        }
    }

    "名前の無いブロックは種類の名前で baseline の記録が分かれる" - {
        "名前の無い konsist { } の User.id を記録したあと、名前の無い fileConstraint { } が User.id を断ると失敗する" {
            val failure = recordThenBreakUnder(
                before = USER_WITH_VAR_ID,
                after = USER_WITH_DEPRECATED_ID,
                recorded = "User.id",
            ) {
                konsist { properties().mustNot { it.isVar } }
                fileConstraint { subject -> deprecatedUserIds(subject) }
            }

            failure.violations.filterIsInstance<UnsatisfiedFileConstraint>()
                .map { it.constraintName to it.declaration } shouldContainExactly listOf("fileConstraint" to "User.id")
        }
    }
})
