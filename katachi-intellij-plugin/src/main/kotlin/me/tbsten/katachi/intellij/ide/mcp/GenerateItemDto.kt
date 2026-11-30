package me.tbsten.katachi.intellij.ide.mcp

import kotlinx.serialization.Serializable

@Serializable
data class GenerateItemDto(
    val templates: List<String>,
    /** generated / skipped / failed / stoppedAtConflict / interrupted / notRun */
    val result: String,
    /** For generated: the files katachi wrote. */
    val files: List<GeneratedFileDto>? = null,
    /** For skipped and stoppedAtConflict: the files that already existed. For interrupted: the expected files that exist now. */
    val existingPaths: List<String>? = null,
    /** For failed: what katachi or Gradle said. */
    val message: String? = null,
)

@Serializable
data class GeneratedFileDto(
    val path: String,
    /** new / overwritten */
    val kind: String,
)
