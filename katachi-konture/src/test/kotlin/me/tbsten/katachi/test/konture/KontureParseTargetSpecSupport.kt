@file:OptIn(InternalKatachiApi::class, ExperimentalKatachiApi::class)
package me.tbsten.katachi.test.konture

import java.io.File
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.RoleScope
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.konture.KontureConstraintScope
import me.tbsten.katachi.konture.konture

/** [use] run over a fixture holding the explorer's wildcard shape: `src/wild/`, `src/data/` and `src/domain/`, plus [extra]. */
internal fun <T> wildcardProject(vararg extra: Pair<String, String>, use: (File) -> T): T = fixtureProject(
    "src/wild/WildViewModel.kt" to WILD_VIEW_MODEL_KT,
    "src/data/UserRepository.kt" to USER_REPOSITORY_KT,
    "src/domain/GetUser.kt" to DOMAIN_GET_USER_KT,
    *extra,
    use = use,
)

/**
 * One run over [root] with `src/wild/` under its own `konture { }` and, unless [dataRole] is
 * false, `src/data/` and `src/domain/` held by a role with no constraint. [secondRole] adds
 * `src/wild2/` under a `konture { }` of its own; [firstRole] is written into a role that comes
 * before them all and holds the project root marker.
 */
internal fun wildcardRun(
    root: File,
    dataRole: Boolean = true,
    secondRole: Boolean = false,
    testRole: Boolean = false,
    firstRole: RoleScope.() -> Unit = {},
    rule: KontureConstraintScope.() -> Unit,
): List<Violation> {
    val projectArchitecture = architecture {
        files = wholeTree()
        "app".group {
            "Root".role {
                firstRole()
                layout { "gradlew".file() }
            }
            "Wild".role {
                layout {
                    "src/wild" {
                        "*.kt".file()
                        "規約".konture { rule() }
                    }
                }
            }
            if (secondRole) {
                "Wild2".role {
                    layout {
                        "src/wild2" {
                            "*.kt".file()
                            "規約".konture { rule() }
                        }
                    }
                }
            }
            if (dataRole) {
                "Data".role {
                    layout {
                        "src/data" / "*.kt".file()
                        "src/domain" / "*.kt".file()
                    }
                }
            }
            if (testRole) {
                "TestFakes".role { layout { "src/test" / "*.kt".file() } }
            }
        }
    }
    return projectArchitecture.validate(RealFileSystem(root), FileConstraintCheck())
}

/** The explorer's `WildViewModel`: a bare `UserRepository` under two wildcard imports, its class on line 6. */
internal val WILD_VIEW_MODEL_KT: String = """
    package com.example.wild

    import com.example.data.*
    import com.example.domain.*

    class WildViewModel(private val repo: UserRepository) {
        fun load(): String = repo.find("1")
    }
""".trimIndent() + "\n"

/** The same shape in a second package, for a second constraint over other files. */
internal val OTHER_VIEW_MODEL_KT: String = """
    package com.example.wild2

    import com.example.data.*
    import com.example.domain.*

    class OtherViewModel(private val repo: UserRepository) {
        fun load(): String = repo.find("2")
    }
""".trimIndent() + "\n"

/** The class [WILD_VIEW_MODEL_KT] names, in the first of the two wildcard-imported packages. */
internal val USER_REPOSITORY_KT: String = """
    package com.example.data

    interface UserRepository { fun find(id: String): String }
""".trimIndent() + "\n"

/** A class of the same simple name under `src/test`, which no production file sees. */
internal val TEST_USER_REPOSITORY_KT: String = """
    package com.example.domain

    class UserRepository
""".trimIndent() + "\n"

/** A class in the second package, so that both wildcard imports name a package the project has. */
internal val DOMAIN_GET_USER_KT: String = """
    package com.example.domain

    class GetUser
""".trimIndent() + "\n"

/** The root of a three-step hierarchy: `Base` on line 3. */
internal val BASE_KT: String = """
    package com.example

    interface Base
""".trimIndent() + "\n"

/** The middle of it: `Middle : Base` on line 3. */
internal val MIDDLE_KT: String = """
    package com.example

    interface Middle : Base
""".trimIndent() + "\n"

/** The leaf: `Leaf : Middle` on line 3, which reaches `Base` only through `Middle`. */
internal val LEAF_KT: String = """
    package com.example

    class Leaf : Middle
""".trimIndent() + "\n"
