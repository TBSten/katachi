package me.tbsten.katachi.test.dsl

/*
 * Taking a random layout apart: counting and naming its `*`s, and shrinking a counterexample (see
 * RandomLayoutSpecSupport.kt).
 */

// region naming a `*`

/** How many places [nodes] has that a `capture(...)` may replace: whole-level `*`s. */
internal fun starCount(nodes: List<RNode>): Int = nodes.sumOf { node ->
    when (node) {
        is RNode.Dir -> node.segs.count { it is RSeg.Star } + starCount(node.children)
        is RNode.File -> node.dirs.count { it is RSeg.Star }
        RNode.AnyFile, RNode.Ignore -> 0
    }
}

/** Whether [nodes] still holds the `*` [markOneStar] chose. */
internal fun hasChosenStar(nodes: List<RNode>): Boolean = nodes.any { node ->
    when (node) {
        is RNode.Dir -> node.segs.any { it is RSeg.Star && it.chosen } || hasChosenStar(node.children)
        is RNode.File -> node.dirs.any { it is RSeg.Star && it.chosen }
        RNode.AnyFile, RNode.Ignore -> false
    }
}

/** [nodes] with the [index]th place [starCount] counts marked as the one to name. */
internal fun markOneStar(nodes: List<RNode>, index: Int): List<RNode> {
    var remaining = index
    fun segs(list: List<RSeg>): List<RSeg> = list.map { s ->
        if (s is RSeg.Star) {
            (if (remaining == 0) RSeg.Star(chosen = true) else s).also { remaining-- }
        } else {
            s
        }
    }

    fun walk(list: List<RNode>): List<RNode> = list.map { node ->
        when (node) {
            is RNode.Dir -> RNode.Dir(segs(node.segs), walk(node.children))
            is RNode.File -> RNode.File(segs(node.dirs), node.name)
            RNode.AnyFile, RNode.Ignore -> node
        }
    }
    return walk(nodes)
}

// endregion

// region shrinking

/** Every layout one step smaller than [nodes]: a declaration, a child or a level fewer. */
internal fun smallerLayouts(nodes: List<RNode>): Sequence<List<RNode>> = sequence {
    for (i in nodes.indices) {
        yield(nodes.filterIndexed { j, _ -> j != i })
        for (smaller in smallerNodes(nodes[i])) yield(nodes.toMutableList().also { it[i] = smaller })
    }
}

private fun smallerNodes(node: RNode): Sequence<RNode> = sequence {
    when (node) {
        is RNode.Dir -> {
            for (i in node.segs.indices) {
                if (node.segs.size > 1) yield(node.copy(segs = node.segs.filterIndexed { j, _ -> j != i }))
            }
            for (children in smallerLayouts(node.children)) yield(node.copy(children = children))
        }

        is RNode.File -> for (i in node.dirs.indices) {
            yield(node.copy(dirs = node.dirs.filterIndexed { j, _ -> j != i }))
        }

        RNode.AnyFile, RNode.Ignore -> Unit
    }
}

/**
 * The smallest input reachable from [failing] by steps of [smaller] that still [fails].
 *
 * Greedy: it takes the first smaller input that still fails and starts over from there, which
 * is enough for the handful of declarations a random layout holds.
 */
internal fun <T> shrink(failing: T, smaller: (T) -> Sequence<T>, fails: (T) -> Boolean): T {
    var current = failing
    var steps = 0
    while (steps < 500) {
        current = smaller(current).firstOrNull { fails(it) } ?: return current
        steps++
    }
    return current
}

// endregion
