package me.tbsten.katachi.dsl.files.internal

internal val GIT_LS_FILES: List<String> = listOf(
    GIT,
    "ls-files",
    "--cached",
    "--others",
    "--exclude-standard",
    "-z",
)
