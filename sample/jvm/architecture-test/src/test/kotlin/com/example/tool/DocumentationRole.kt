package com.example.tool

import com.example.data.repository
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.documentation() = "Documentation".role {
    title = "Documentation"
    summary = "README.md and other explanations for people reading the repository"
    documented = false
    description = """
        Prose for whoever opens this sample. For now it is the single root `README.md`, which says
        what kind of sample this is, which files to read, and which command runs what.

        The list of roles and the description of the layers are not written here. The definition
        itself holds them, and keeping a copy means one of the two will always go stale. What
        `README.md` takes on is limited to what the definition cannot say: the aim of this sample,
        where to start reading, and how to run the checks.

        `documented = false`. A role for explanations aimed at readers does not describe what this
        app is, so it does not appear in the generated documentation. It is still checked, so
        deleting or renaming `README.md` is a violation.
    """.trimIndent()
    example("README.md", "The description of the sample")
    layout {
        "README.md".file()
    }
}
