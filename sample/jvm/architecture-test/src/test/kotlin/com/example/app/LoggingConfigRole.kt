package com.example.app

import com.example.forbiddenContents
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.loggingConfig() = "LoggingConfig".role {
    title = "Logging configuration"
    summary = "The Logback configuration: where logs go and their format"
    description = """
        `logback.xml` lives in `src/main/resources` and is read by Logback when the process
        starts. It decides where logs go and their format. It is not Kotlin and not the server's
        own configuration, so it is a role of its own next to `application.conf`.
    """.trimIndent()
    forbiddenContents = """
        - Server settings such as the port. Those are in `application.conf`
    """.trimIndent()
    example("logback.xml", "Where logs go and their format")
    layout {
        mainSourceSet {
            "resources" {
                "logback.xml".file()
            }
        }
    }
}
