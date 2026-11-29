package me.tbsten.katachi.test.check

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.FileConstraint

/** Two constraints, named `first` and `second`, over the files under `alpha`. */
internal fun twoConstraints(first: FileConstraint, second: FileConstraint): Architecture = architectureOf {
    "domain".group {
        "UseCase".role {
            layout {
                "alpha" {
                    fileConstraint("first", check = first)
                    fileConstraint("second", check = second)
                    "*.kt".file()
                }
            }
        }
    }
}

/**
 * Constraints spread over three roles and several blocks, each rejecting a different subset,
 * so that an answer assembled in the wrong order cannot look right by accident.
 */
internal fun manyConstraints(): Architecture = architectureOf {
    "domain".group {
        "UseCase".role {
            fileConstraint("role wide", check = rejectsEverything())
            layout {
                "alpha" {
                    fileConstraint("alpha all", check = rejectsEverything())
                    fileConstraint("alpha B", check = rejecting("alpha/B.kt"))
                    fileConstraint("alpha none", check = silentCheck())
                    "*.kt".file()
                }
            }
        }
        "Repository".role {
            layout {
                "beta" {
                    fileConstraint("beta E", check = rejecting("beta/E.kt"))
                    fileConstraint("beta all", check = rejectsEverything())
                    "*.kt".file()
                }
            }
        }
    }
    "data".group {
        "Source".role {
            layout {
                fileConstraint("gamma all", check = rejectsEverything())
                "gamma" {
                    fileConstraint("gamma F", check = rejecting("gamma/F.kt"))
                    fileConstraint("gamma all again", check = rejectsEverything())
                    "*.kt".file()
                }
            }
        }
    }
}
