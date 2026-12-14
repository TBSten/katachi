package me.tbsten.katachi.test.template

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.dsl.title

/** How many templates `synthetic-many.json` holds. */
internal const val SYNTHETIC_MANY_COUNT: Int = 300

/**
 * `synthetic-many.json`: [SYNTHETIC_MANY_COUNT] templates, to see a long list stay usable.
 *
 * Templates `T000`..`T299` are spread over ten groups by `index % 10`: `g0`..`g6` sit at the root,
 * and `g7`, `g8`, `g9` are nested as `nested.g7`, `nested.deeper.g8` and `nested.deeper.g9`. So the
 * templates look like `g3.T013` or `nested.deeper.g9.T299`. Each template has one to three
 * parameters by `index % 3`: `name` (String), then `enabled` (Boolean, default true), then
 * `size` (Int, default = index). Even indices have a Japanese title; every fifth has a summary.
 * No template has branches. The JSON lists them group by group (`g0.T000`, `g0.T010`, ...,
 * `nested.deeper.g9.T299`).
 */
internal fun syntheticManyArchitecture(): Architecture = architecture {
    val byGroup = (0 until SYNTHETIC_MANY_COUNT).groupBy { it % 10 }
    for (group in 0..6) {
        "g$group".group { manyRoles(byGroup.getValue(group)) }
    }
    "nested".group {
        "g7".group { manyRoles(byGroup.getValue(7)) }
        "deeper".group {
            "g8".group { manyRoles(byGroup.getValue(8)) }
            "g9".group { manyRoles(byGroup.getValue(9)) }
        }
    }
}

private fun DeclarationContainerScope.manyRoles(indices: List<Int>) {
    for (index in indices) {
        val id = index.toString().padStart(3, '0')
        "T$id".role {
            if (index % 2 == 0) title = "テンプレート $id"
            if (index % 5 == 0) summary = "$id 番目の合成テンプレート"
            layout {
                "src/main/kotlin/many" / "T$id.kt".file().template {
                    val name by stringParameter()
                    val parts = mutableListOf(name)
                    if (index % 3 >= 1) {
                        val enabled by booleanParameter(default = true)
                        parts += enabled.toString()
                    }
                    if (index % 3 == 2) {
                        val size by intParameter(default = index)
                        parts += size.toString()
                    }
                    "// ${parts.joinToString(" ")}\n"
                }
            }
        }
    }
}
