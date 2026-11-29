
@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.konture.konture

/**
 * What a baseline recorded over `konture { }` holds back once the project changes: a violation
 * is recorded under its declaration's name, so that name has to tell apart what a change can
 * swap — a fixed violation in one class and a new one of the same name in another.
 */
class KontureBaselineSpec : FreeSpec({
    "宣言名で baseline の記録が分かれる" - {
        "User.id を記録したあと User.id を直して Order.id を var にすると失敗する" {
            val failure = recordThenBreak(
                before = MODELS_WITH_VAR_USER_ID,
                after = MODELS_WITH_VAR_ORDER_ID,
                recorded = "User.id",
            ) {
                properties { should().beVal() }
            }

            failure.rejectedDeclarations() shouldContainExactly listOf("Order.id")
        }

        "入れ子の HomeScreen.State を記録したあと DetailScreen.State を internal にすると失敗する" {
            val failure = recordThenBreak(
                before = SCREENS_WITH_INTERNAL_HOME_STATE,
                after = SCREENS_WITH_INTERNAL_DETAIL_STATE,
                recorded = "HomeScreen.State",
            ) {
                classes { should().bePublic() }
            }

            failure.rejectedDeclarations() shouldContainExactly listOf("DetailScreen.State")
        }

        "GetUser.invoke を記録したあと GetOrder.invoke を internal にすると失敗する" {
            val failure = recordThenBreak(
                before = USE_CASES_WITH_INTERNAL_GET_USER,
                after = USE_CASES_WITH_INTERNAL_GET_ORDER,
                recorded = "GetUser.invoke",
            ) {
                functions { should().bePublic() }
            }

            failure.rejectedDeclarations() shouldContainExactly listOf("GetOrder.invoke")
        }

        "String.toDto を記録したあと String.toDto を直して Int.toDto を internal にすると失敗する" {
            val failure = recordThenBreak(
                before = "package com.example\n\ninternal fun String.toDto(): Int = 1\n",
                after = "package com.example\n\nfun String.toDto(): Int = 1\n\ninternal fun Int.toDto(): Int = 1\n",
                recorded = "String.toDto",
            ) {
                functions { should().bePublic() }
            }

            failure.rejectedDeclarations() shouldContainExactly listOf("Int.toDto")
        }
    }

    "名前の無いブロックは種類の名前で baseline の記録が分かれる" - {
        "名前の無い konture { } の User.id を記録したあと、名前の無い fileConstraint { } が User.id を断ると失敗する" {
            val failure = recordThenBreakUnder(
                before = USER_WITH_VAR_ID,
                after = USER_WITH_DEPRECATED_ID,
                recorded = "User.id",
            ) {
                konture { properties { should().beVal() } }
                fileConstraint { subject -> deprecatedUserIds(subject) }
            }

            failure.violations.filterIsInstance<UnsatisfiedFileConstraint>()
                .map { it.constraintName to it.declaration } shouldContainExactly listOf("fileConstraint" to "User.id")
        }
    }
})
