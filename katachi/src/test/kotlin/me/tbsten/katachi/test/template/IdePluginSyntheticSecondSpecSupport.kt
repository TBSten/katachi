package me.tbsten.katachi.test.template

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.dsl.title

/**
 * `synthetic-second.json`: a second definition module, to put next to `synthetic-structure.json`.
 *
 * - `AllTypes`: the same template as in structure, with the same parameter names and types.
 * - `a.Shallow`: the same template as in structure, but `withImpl` is a String here (a Boolean
 *   there) and `style` is gone; `name` keeps its type.
 * - `Counter`: the same template, and `name` is an Int in both.
 * - `second.OnlyHere`, `second.AlsoOnlyHere` and `SecondRoot` (root): only in this module.
 *
 * JSON order: `AllTypes`, `SecondRoot`, `Counter`, `a.Shallow`, `second.OnlyHere`,
 * `second.AlsoOnlyHere`.
 */
internal fun syntheticSecondArchitecture(): Architecture = architecture {
    "AllTypes".role {
        title = "全部の型（2つ目）"
        layout {
            "src/main/kotlin/allTypes" / "AllTypesSecond.kt".file().template {
                val name by stringParameter()
                val label by stringParameter(default = "ラベル")
                val enabled by booleanParameter()
                val verbose by booleanParameter(default = false)
                val count by intParameter()
                val pageSize by intParameter(default = 20)
                val mode by enumParameter(SyntheticMode.entries)
                val fallbackMode by enumParameter(default = SyntheticMode.Compact)
                "// $label $enabled $verbose $count $pageSize ${mode.name} ${fallbackMode.name}\nclass ${name}Second\n"
            }
        }
    }
    "a".group {
        "Shallow".role {
            title = "浅い（2つ目）"
            layout {
                "src/main/kotlin/a" / "Shallow.kt".file().template {
                    val name by stringParameter()
                    val withImpl by stringParameter(default = "yes")
                    "// $withImpl\ninterface $name\n"
                }
            }
        }
    }
    "second".group {
        "OnlyHere".role {
            title = "2つ目だけ"
            layout {
                "src/main/kotlin/second" / "OnlyHere.kt".file().template {
                    val name by stringParameter()
                    "class ${name}OnlyHere\n"
                }
            }
        }
        "AlsoOnlyHere".role {
            layout {
                "src/main/kotlin/second" / "AlsoOnlyHere.kt".file().template {
                    val name by stringParameter()
                    val count by intParameter(default = 3)
                    "val ${name}Count: Int = $count\n"
                }
            }
        }
    }
    "SecondRoot".role {
        summary = "2つ目のルート直下"
        layout {
            "src/main/kotlin/secondRoot" / "SecondRoot.kt".file().template {
                val name by stringParameter()
                "class ${name}SecondRoot\n"
            }
        }
    }
    "Counter".role {
        title = "カウンター"
        layout {
            "src/main/kotlin/counter" / "Counter.kt".file().template {
                val name by intParameter()
                "const val COUNTER: Int = $name\n"
            }
        }
    }
}
