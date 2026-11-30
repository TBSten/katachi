@file:OptIn(ExperimentalKatachiApi::class)

package com.example.domain

import com.example.allowedContents
import com.example.data.repository
import com.example.forbiddenContents
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.declarations.ktFileContent

fun DeclarationContainerScope.model() = "Model".role {
    title = "Model"
    summary = "The values the domain handles, used as-is for API input and output too"
    description = """
        The values the application handles. `Health` is a `@Serializable` data class with `status`
        and `version`; the Repository creates it, the Service passes it along, and the Controller
        uses it as-is as the response body of `GET /health`.

        Not separating domain models from API payloads is a form this sample chose on purpose.
        They are one thing for now, so that if the two start to drift apart, a new DTO role can be
        added to the API layer to split them.

        The name is simply what the value represents, with no suffix (`Health`, not
        `HealthModel`). Only `.kt` files directly in the `model` package whose name starts with a
        capital letter are covered; a directory dug beneath it does not fall under this role.
    """.trimIndent()
    allowedContents = "Only data classes, enums, value objects and computations closed over those values may be placed here."
    forbiddenContents = """
        - Fetching or saving. I/O is the repository's role
        - Dependencies on Ktor. A model may know about `kotlinx.serialization` and no further
    """.trimIndent()
    example("Health", "Running status and version")
    layout {
        // A model is named after the thing it models, so the package is the only
        // marker, and a type name starts with a capital letter (`[A-Z]` matches one
        // character of that range). Any such `.kt` directly in it counts; a subdirectory does not.
        mainSourceSet / kotlin / "com/example/model" / "[A-Z]*".ktFile()
    }
    // A model may know about kotlinx.serialization and no further. The file holds the value it is
    // named after (Health.kt -> Health), and that value holds read-only properties and the
    // computations over them; a `var` or a second top-level declaration fails.
    ktFileContent {
        `package`("com.example.model")

        `import`("kotlin.**")
        `import`("kotlinx.serialization.**")

        required(data or enum or value, `class`, fileName) { // @Serializable data class Health(...)
            allow(`val`, "*").count(max = 10)                // status, version; ten at most, or split the model
            allow(`fun`, "*")
        }
    }
}
