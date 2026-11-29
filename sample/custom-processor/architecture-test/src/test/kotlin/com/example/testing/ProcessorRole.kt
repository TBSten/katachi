package com.example.testing

import com.example.allowedContents
import com.example.forbiddenContents
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.gradle.*
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.processor() = "Processor".role {
    title = "Processor"
    summary = "The ArchitectureProcessor implementations this project wrote itself. They read the definition and produce something"
    description = """
        This project's own code that reads a katachi definition and produces something. It is the one
        thing this sample wants to show; the application under `src/main/kotlin` is there only to
        provide what these read.

        There are three, each of a different shape.

        - `RoleFileCount` - no arguments. Implements `ArchitectureProcessorNoArg` as an `object` and
          counts files from `context.roles` and `context.filesOf(role)`
        - `RoleTable` - typed arguments. Has a `@Serializable data class Args` and receives
          `String` / `List<String>` / `Int` / enum from `--arg`
        - `RoleDocCoverage` - a check. Its answer is its own `Report` rather than `List<Violation>`,
          and when there is a problem it returns `Result.failure` to fail `katachiRoleDocCoverage`

        All three are registered in `katachi { processors { register(...) } }` of
        `architecture-test/build.gradle.kts` and can be run with the `katachi<Key>` task of each
        registered key (`katachiRoleTable` and so on). A processor whose registration was forgotten
        cannot be called from the command line, but calling it from a test with
        `projectArchitecture.process(...)` needs no registration.

        `layout { }` allows the `.kt` files directly in the `processors` package. File names are not
        restricted (one processor per file is a convention written in this text, not something that is
        rejected mechanically).
    """.trimIndent()
    allowedContents = "Only implementations of `ArchitectureProcessor` and the types of their arguments and results belong here."
    forbiddenContents = """
        - Declarations of roles or groups. Those belong to the architecture definition role. A
          definition writes a shape and a processor reads it, and mixing them makes "which one is
          decided first?" unreadable
        - Application code. A processor runs at build time and is never called from `main()`
    """.trimIndent()
    example("RoleFileCount", "The smallest form, without arguments")
    example("RoleTable", "A form that takes typed arguments")
    example("RoleDocCoverage", "A check that fails the run with Result.failure")
    layout {
        "architecture-test" / testSourceSet / kotlin / "com/example" / "processors" / "*".ktFile()
    }
}
