package me.tbsten.katachi.test.template

import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.test.check.architectureOf

val repositoryPair = architectureOf {
    "data".group {
        "Repository".role {
            layout {
                "repository" / "${capture("name")}Repository.kt".file().template(id = "repository") {
                    "interface ${captureValue("name")}Repository"
                }
                "repository" / "${capture("name")}RepositoryImpl.kt".file().template(id = "repositoryImpl") {
                    "class ${captureValue("name")}RepositoryImpl : ${captureValue("name")}Repository"
                }
            }
        }
    }
}

internal enum class Color { Red, Blue }

internal enum class Size { Small, Large }
