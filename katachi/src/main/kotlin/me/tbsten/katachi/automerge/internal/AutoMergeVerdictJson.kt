package me.tbsten.katachi.automerge.internal

import me.tbsten.katachi.automerge.AutoMergeVerdict
import me.tbsten.katachi.diff.internal.DiffData
import me.tbsten.katachi.diff.internal.diffRecord
import me.tbsten.katachi.diff.internal.renderJson

internal fun verdictJson(verdict: AutoMergeVerdict): String = diffRecord {
    put("shouldReview", verdict.shouldReview)
    put("changedRoles", verdict.changedRoles.map(DiffData::Text))
    put("reasons", verdict.reasons.map(DiffData::Text))
}.renderJson()
