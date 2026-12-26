@file:OptIn(ExperimentalKatachiApi::class)

package com.example.app

import com.example.forbiddenContents
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.dsl.xml.xmlFile
import me.tbsten.katachi.xml.xmlFileContent

fun DeclarationContainerScope.loggingConfig() = "LoggingConfig".role {
    title = "Logging configuration"
    summary = "The Logback configuration: where logs go and their format"
    description = """
        `logback.xml` lives in `src/main/resources` and is read by Logback when the process
        starts. It decides where logs go and their format. It is not Kotlin and not the server's
        own configuration, so it is a role of its own next to `application.conf`.

        What the file may hold is written with `xmlFileContent { }`, the way the file itself is
        written: appenders, one root logger and per-package levels. A level that is not a Logback
        level, or an element nobody asked for, fails the test.
    """.trimIndent()
    forbiddenContents = """
        - Server settings such as the port. Those are in `application.conf`
    """.trimIndent()
    example("logback.xml", "Where logs go and their format")
    layout {
        mainSourceSet {
            "resources" {
                "logback".xmlFile()
            }
        }
    }
    // What logback.xml may hold. Each element lists the attributes and children it may have, and
    // nothing else may be there (deny by default).
    "Appenders, one root logger and per-package levels only".xmlFileContent {
        required("configuration") {
            requiredElement("appender") {      // <appender name="STDOUT" class="…">
                requiredAttribute("name")
                requiredAttribute("class")
                anythingInside()               // the encoder and its pattern are Logback's own
            }
            requiredElement("root") {          // <root level="INFO"> … </root>
                requiredAttribute("level", "{TRACE,DEBUG,INFO,WARN,ERROR}")
                allowElement("appender-ref") { requiredAttribute("ref") }
            }
            allowElement("logger") {           // <logger name="io.netty" level="INFO"/>
                requiredAttribute("name")
                allowAttribute("level", "{TRACE,DEBUG,INFO,WARN,ERROR}")
            }
        }
    }
}
