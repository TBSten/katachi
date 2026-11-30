package me.tbsten.katachi.test.template

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.test.check.architectureOf

val homeSet: Architecture = templateSetArchitecture {
    title = "新しい画面"
    val name by stringParameter()
    val withState by booleanParameter(default = true)
    template("feature.FeatureScreen") { arg("name", name) }
    template("feature.FeatureViewModel") {
        arg("name", "${name}Main")
        arg("withState", withState)
        arg("size", 3)
    }
}

/** `feature` with a set that cannot be previewed (`Broken`) and one that can (`Good`). */
internal fun brokenAndGood(): Architecture =
    architectureOf {
        "feature".group {
            "FeatureScreen".role {
                layout { "feature" / "${capture("name")}Screen.kt".file().template { "screen ${captureValue("name")}" } }
            }
            "Broken".templateSet { template("feature.FeatureScreen") }
            "Good".templateSet {
                val name by stringParameter()
                template("feature.FeatureScreen") { arg("name", name) }
            }
        }
    }
