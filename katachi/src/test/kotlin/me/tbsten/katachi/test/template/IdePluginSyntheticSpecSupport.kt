package me.tbsten.katachi.test.template

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.dsl.title

internal enum class SyntheticMode { Compact, Expanded }

internal enum class SyntheticStyle { Plain, Fancy, Minimal }

/**
 * `synthetic-structure.json`: one definition module that covers the shapes a template can take.
 *
 * The roles are declared going back and forth between depths (root, `a/Shallow`, `a/b/c/Deep`,
 * `a/b/Middle`, `other/...`, root again), but the JSON lists the root's roles first and then each
 * group depth-first: `AllTypes`, `Counter`, `a.Shallow`, `a.b.Middle`, `a.b.c.Deep`,
 * `other.Broken`, `other.Wildcard`.
 *
 * Every `.template { }` here writes to one fixed file name -- a template's file no longer varies
 * with a String parameter's value (design draft section 1: only `capture("...")` moves a file
 * around; a plain parameter can only change a file's content). Which `template` shows what (the
 * IDE plugin's tests rely on this table):
 * - `AllTypes` (root, depth 0): every parameter type with and without a default -- `name`,
 *   `label` (String), `enabled`, `verbose` (Boolean), `count`, `pageSize` (Int), `mode`,
 *   `fallbackMode` (enum `SyntheticMode`). Japanese title and a summary. One file.
 * - `a.Shallow` (depth 1): branches. `withImpl` (default true) drops `implSuffix` when false;
 *   `withTest` (default false) adds `testName` when true; `style` (enum `SyntheticStyle`, default
 *   Plain) adds `decoration` at Fancy. A branch can no longer add or remove a *file* (one
 *   `.template { }` always writes exactly one), only parameters -- unlike HEAD's role-based
 *   version, which wrote an extra file per branch.
 * - `a.b.c.Deep` (depth 3): `itemName` defaults to `${name}Item`, a default read from another
 *   parameter. No title, no summary.
 * - `a.b.Middle` (depth 2): its one file's path is `capture("name")`, and its block also
 *   declares a parameter named `name` -- the same name a capture there already owns, which
 *   `KatachiTemplateParameterConflictException` refuses at the template's entry point (design
 *   draft section 1). So, like `other.Broken`, it is not in `details` and its `conflict` is
 *   `true`. English title, no summary.
 * - `other.Broken`: throws for a placeholder, so it is not in `details` and its `conflict` is
 *   `true`.
 * - `other.Wildcard`: its directory is `feature/${capture("feature")}`, so the IDE plugin offers
 *   the project's `feature/home` and `feature/settings` (IdePluginSyntheticJsonSpec's project) as
 *   candidates it reads from the tree, and the file's `path` is filled from the typed values.
 *   Its file name is `${capture("name")}Screen` (a capture, not a
 *   parameter, since only a capture can move a file), so the IDE plugin's own placeholder
 *   substitution (captures fold into the same lookup as parameters) still fills it in from the
 *   `name` field, `HomeScreen.kt` once typed `Home`.
 * - `Counter` (root again, declared last): `name` is an Int here, while it is a String in
 *   `AllTypes`, `a.Shallow`, `a.b.c.Deep` (same name, same type). Title only. A required Int
 *   previews as `0`.
 */
internal fun syntheticStructureArchitecture(): Architecture = architecture {
    "AllTypes".role {
        title = "全部の型"
        summary = "string / boolean / int / enum を既定値ありなしで1つずつ持つ"
        layout {
            "src/main/kotlin/allTypes" / "AllTypes.kt".file().template {
                val name by stringParameter()
                val label by stringParameter(default = "ラベル")
                val enabled by booleanParameter()
                val verbose by booleanParameter(default = false)
                val count by intParameter()
                val pageSize by intParameter(default = 20)
                val mode by enumParameter(SyntheticMode.entries)
                val fallbackMode by enumParameter(default = SyntheticMode.Compact)
                "// $label $enabled $verbose $count $pageSize ${mode.name} ${fallbackMode.name}\nclass $name\n"
            }
        }
    }
    "a".group {
        "Shallow".role {
            title = "浅い"
            summary = "Boolean と enum の分岐で引数が増減する"
            layout {
                "src/main/kotlin/a" / "Shallow.kt".file().template {
                    val name by stringParameter()
                    val withImpl by booleanParameter(default = true)
                    val withTest by booleanParameter(default = false)
                    val style by enumParameter(default = SyntheticStyle.Plain)
                    val parts = mutableListOf("interface $name")
                    if (withImpl) {
                        val implSuffix by stringParameter(default = "Impl")
                        parts += "class $name$implSuffix : $name"
                    }
                    if (withTest) {
                        val testName by stringParameter(default = "${name}Test")
                        parts += "class $testName"
                    }
                    if (style == SyntheticStyle.Fancy) {
                        val decoration by stringParameter(default = "*")
                        parts += "// $decoration"
                    }
                    parts.joinToString("\n") + "\n"
                }
            }
        }
        "b".group {
            "c".group {
                "Deep".role {
                    layout {
                        "src/main/kotlin/a/b/c" / "Deep.kt".file().template {
                            val name by stringParameter()
                            val itemName by stringParameter(default = "${name}Item")
                            "class $name\nclass $itemName\n"
                        }
                    }
                }
            }
            "Middle".role {
                title = "Middle"
                layout {
                    "src/main/kotlin/a/b" / capture("name").file().template {
                        // Same name as the path's own capture: refused at the entry point
                        // (KatachiTemplateParameterConflictException), so this never reaches details.
                        val name by stringParameter()
                        "class $name\n"
                    }
                }
            }
        }
    }
    "other".group {
        "Broken".role {
            title = "壊れたテンプレート"
            layout {
                "src/main/kotlin/other" / "Broken.kt".file().template {
                    val name by stringParameter()
                    // A placeholder is not a real name, and this template refuses it.
                    if (name.startsWith("$")) throw IllegalStateException("no preview for $name")
                    "class $name\n"
                }
            }
        }
        "Wildcard".role {
            summary = "生成先のモジュールが決まらない"
            layout {
                "feature/${capture("feature")}" {
                    "src/main/kotlin" / "${capture("name")}Screen.kt".file().template {
                        "fun ${captureValue("name")}Screen() {}\n"
                    }
                }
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
