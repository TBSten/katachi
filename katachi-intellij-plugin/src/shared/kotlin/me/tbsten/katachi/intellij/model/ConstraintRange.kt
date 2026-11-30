package me.tbsten.katachi.intellij.model

/** `FileConstraintRange`: whether a constraint applies to the whole subtree of its anchors or only to their direct files. */
internal sealed interface ConstraintRange : JsonNamed {
    data object Subtree : ConstraintRange { override val jsonName: String get() = "Subtree" }
    data object DirectOnly : ConstraintRange { override val jsonName: String get() = "DirectOnly" }
    data class Unknown(override val jsonName: String) : ConstraintRange

    companion object {
        val known: List<ConstraintRange> = listOf(Subtree, DirectOnly)
        fun of(name: String): ConstraintRange = known.firstOrNull { it.jsonName == name } ?: Unknown(name)
    }
}

/** An enum-like value of the JSON that keeps the name it was written with, so one this plugin does not know survives. */
internal interface JsonNamed {
    val jsonName: String
}
