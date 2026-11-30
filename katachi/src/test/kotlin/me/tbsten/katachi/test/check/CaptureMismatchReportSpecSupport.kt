package me.tbsten.katachi.test.check

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.LayoutScope
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.pascalCase

val captureMismatchReportDefinition = architectureOf {
    "feature".group {
        "Component".role {
            layout {
                "feature" / capture("feature") / "src" / capture("feature") / "component" / capture("name").ktFile()
            }
        }
    }
}

/** A feature module's API, with the package level below `com/example/feature` written by [packageLevel]. */
internal fun featureApi(sourceRoot: String = "kotlin", packageLevel: LayoutScope.() -> String): Architecture = architectureOf {
    "Feature".group {
        "FeatureApi".role {
            layout {
                "feature" / capture("feature") / "api" {
                    mainSourceSet / sourceRoot / "com/example/feature" / packageLevel() / "api" /
                        "${capture("feature").pascalCase}Api".ktFile()
                }
            }
        }
    }
}
