package com.example.kmp.testing

import com.example.kmp.forbiddenContents
import com.example.kmp.testing.baselineFile
import com.example.kmp.testing.customProcessor
import com.example.kmp.testing.definitionSections
import com.example.kmp.testing.fake
import com.example.kmp.testing.generatedDocumentation
import com.example.kmp.testing.layoutSnapshot
import com.example.kmp.testing.processorMetadata
import com.example.kmp.testing.processorSpec
import com.example.kmp.testing.projectArchitectureSpec
import com.example.kmp.testing.test
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.testingGroup() = "Testing".group {
    title = "Testing support"
    summary = "Test doubles, the test code itself, the katachi architecture definition, the documents and snapshot written from it, and the ledger of shelved violations"
    description = """
        The roles around testing: Fake (commonMain of `:testing`), Test (the tests of each
        module), the roles of `:architecture-test` (DefinitionSections, ProjectArchitectureSpec, and the
        processors package's CustomProcessor, ProcessorMetadata and ProcessorSpec),
        GeneratedDocumentation (`docs/` at the root), LayoutSnapshot (`snapshots/` at the root)
        and BaselineFile (`katachi-baseline.json` at the root, the ledger of shelved violations).

        Keeping the architecture definition apart from Test is the main point of this group. The
        definition is not test code. Its job is to describe the shape of the project, and the
        test that checks it against the real directories is a single line. `:architecture-test`
        holds several kinds of file (the entry, groups, roles, the one test, katachi's own specs,
        custom processors), so each kind is a role and none of them has to be a catch-all. The
        entry, the group and role files and the one test are declared by katachi-konsist's
        `katachiDefinition()`, so those four roles are in the `KatachiDefinition` group, not here.

        The definition sits in a dedicated `:architecture-test` module because this is KMP.
        katachi is a JVM library, and the other modules of this build are KMP with only Android
        and iOS, so there is no `commonTest` anywhere to hold the definition. Preparing one
        `kotlin("jvm")` module is also the shape katachi recommends. Its package cannot be derived
        from the module path (applied as is it would become `com/example/kmp/architectureTest`),
        so the roles of this module write `com/example/kmp` directly.

        Fake living in `commonMain` instead of `commonTest` is also a shape this group shows.
        A test source set cannot be referenced from other modules, so code written for tests
        sometimes has to sit in a production source set. `:testing` is a module cut out for that
        purpose, and nothing in the app itself depends on it.

        GeneratedDocumentation and LayoutSnapshot are separate from the definition roles for the
        same reason. A person writes the definition, `katachiDocs` writes `docs/`, and
        `:architecture-test:test` writes `snapshots/`. The places where you may edit by hand are
        opposite, so merging them into one role would make it impossible to say which one to fix.
        It is also an example of generated output outside `build/` still needing a role.

        The generated files are kept apart from each other too, because their readers differ.
        `docs/` is the page opened by someone who came to read the definition, and `snapshots/`
        is the text seen by whoever reviews the diff of a changed definition.
    """.trimIndent()
    forbiddenContents = """
        - The code of the app itself. What is here is code "for tests" and the description of the project
    """.trimIndent()

    fake()
    test()
    definitionSections()
    projectArchitectureSpec()
    customProcessor()
    processorMetadata()
    processorSpec()
    generatedDocumentation()
    layoutSnapshot()
    baselineFile()
}
