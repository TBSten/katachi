package me.tbsten.katachi.konsist.katachi.internal

internal fun String.lowerFirst(): String = replaceFirstChar { it.lowercase() }

/**
 * The pattern of the function a `Group` or `Role` file declares: the file's name without the
 * suffix its role's [configured] file name ends in, then `*` so a word can follow where the
 * plain name is taken. A group keeps its suffix after the `*` (`api*Group`); a role does not
 * (`dsl*`). Without a `*` in [configured], a role file still drops `Role`.
 */
internal fun functionNameOf(fileName: String, configured: String, keepSuffix: Boolean): String {
    val suffix = if ('*' in configured) configured.substringAfterLast('*') else if (keepSuffix) "" else "Role"
    val base = fileName.removeSuffix(suffix).lowerFirst()
    return if (keepSuffix) "$base*$suffix" else "$base*"
}
