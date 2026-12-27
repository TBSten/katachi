# Module katachi

The DSL to declare a project's architecture, the check that walks a real project against that
definition, and the processor that turns the same definition into generated documentation or
generated code.

A definition is one value: `architecture { }` builds it, a top level `val` holds it, and a test
asserts it. Everything else in this module reads that same value, so a place for files is written
once and the check, the templates and the reports all agree on it.

## Example 1: declare where files go, and check it in a test

```kt
// architecture-test/src/test/kotlin/com/example/ProjectArchitecture.kt
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary

val projectArchitecture = architecture {
    gradle() // the wrapper, the settings script, the build scripts, ...
    "Domain".group {
        "UseCase".role {
            summary = "A single app-specific behavior that happens on a screen"
            layout { "domain" / mainSourceSet / kotlin / "com/example/useCase" / "*UseCase".ktFile() }
        }
    }
}
```

```kt
// architecture-test/src/test/kotlin/com/example/ProjectArchitectureTest.kt
import me.tbsten.katachi.check.assert

class ProjectArchitectureTest {
    @Test
    fun `the project matches its definition`() = projectArchitecture.assert()
}
```

Only what a role declares is allowed. A file no `layout { }` covers fails the test as
`[UnexpectedFile]`, so the set of places a file can end up does not quietly grow.

## Example 2: run the same definition from the command line

With the Gradle plugin applied and `katachi { architecture = "com.example.projectArchitecture" }`
written, the processors of this module are tasks.

```sh
./gradlew :architecture-test:test                                  # the check
./gradlew :architecture-test:katachiTemplates                      # which templates the definition has
./gradlew :architecture-test:katachiDiff --arg before=origin/main  # which roles a change touched
./gradlew :architecture-test:katachiDocs                           # one page per role
```

# Package me.tbsten.katachi

Markers and the exception bases every other package builds on: the two opt-in annotations, and
the three roots of katachi's exception hierarchy.

## Example 1: opt in to an experimental API

Much of what lies beyond `architecture { }` and `assert()` is marked `@ExperimentalKatachiApi`:
its shape can still change between releases, and the compiler asks for an opt-in.

```kt
import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.assert

@OptIn(ExperimentalKatachiApi::class)
class ProjectArchitectureTest {
    @Test
    fun `the project matches its definition`() = projectArchitecture.assert(FileConstraintCheck())
}
```

## Example 2: tell a wrong definition apart from an environment that cannot run the check

```kt
import me.tbsten.katachi.KatachiCheckException
import me.tbsten.katachi.KatachiDeclarationException

try {
    projectArchitecture.assert()
} catch (cause: KatachiDeclarationException) {
    println("Fix the definition: ${cause.message}")
} catch (cause: KatachiCheckException) {
    println("katachi could not run here: ${cause.message}")
}
```

A failed check is neither of them: it is a
[KatachiArchitectureAssertionError][me.tbsten.katachi.check.KatachiArchitectureAssertionError],
an `AssertionError`, so a test framework reports it as a failed test.

# Package me.tbsten.katachi.check

The entry points that turn an [Architecture][me.tbsten.katachi.dsl.Architecture] and a project
into a pass or a failure — `assert`, `validate`, the `layout { }` check and the check that evaluates
`fileConstraint { }` blocks — and what they find while they walk a project: a violation, its kind
and severity, and the warnings a definition can carry on its own.

## Example 1: fail a test when the project and the definition disagree

`assert()` checks the layout: every file is somewhere a role declared, and every file a role
requires is there.

```kt
import me.tbsten.katachi.check.assert

class ProjectArchitectureTest {
    @Test
    fun `the project matches its definition`() = projectArchitecture.assert()
}
```

## Example 2: check what the files hold as well

`fileConstraint { }`, `konsist { }` and `ktFileContent { }` blocks are evaluated only when
`FileConstraintCheck()` is passed. A block nothing evaluated is reported as
`[UncheckedFileConstraint]` rather than passing quietly.

```kt
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.assert

projectArchitecture.assert(FileConstraintCheck())
```

## Example 3: read the violations instead of failing

```kt
import me.tbsten.katachi.check.Severity
import me.tbsten.katachi.check.validate

val violations = projectArchitecture.validate()
violations
    .filter { it.severity == Severity.Error }
    .forEach { println("[${it.label}] ${it.path}") }
```

# Package me.tbsten.katachi.diff

`katachiDiff`: writes which groups and roles a git diff touched, as HTML and Markdown, so a
reviewer sees which part of the architecture a change lands in, and as JSON and YAML, for a script
to read. It holds the processor behind the
task, `diffWeight` — how much a change in a group or a role counts — and the exceptions raised
when the refs, the pull request or a weight cannot be used.

## Example 1: report what a branch or a pull request touched

```sh
./gradlew :architecture-test:katachiDiff --arg before=origin/main
./gradlew :architecture-test:katachiDiff --arg pr=1234
```

The four files are written to `architecture-test/build/katachi/diff/`.

## Example 2: make a change to one role count for more

```kt
import me.tbsten.katachi.diff.diffWeight

val projectArchitecture = architecture {
    "Domain".group {
        diffWeight = 2.0 // every role of the group, unless a role writes its own
        "UseCase".role { layout { "domain" / "*UseCase".ktFile() } }
    }
    "Testing".group {
        "RoleDefinition".role {
            diffWeight = 10.0
            layout { "architecture-test" / testSourceSet / kotlin / "**" / "*Role".ktFile() }
        }
    }
}
```

## Example 3: run it from code

```kt
import me.tbsten.katachi.diff.DiffReport
import me.tbsten.katachi.processor.process

projectArchitecture.process(DiffReport, DiffReport.Args(before = "origin/main", after = "HEAD")).getOrThrow()
```

# Package me.tbsten.katachi.docs

Writes the role reference of a definition to disk, as Markdown.

## Example 1: write a page per role from what the definition says

What a page says comes from the definition: `title`, `summary`, `description`, `example(...)`
and the `layout { }` of each role.

```kt
"UseCase".role {
    title = "Use case"
    summary = "A single app-specific behavior that happens on a screen"
    description = """
        The UI calls use cases only; it never touches a repository directly.
    """.trimIndent()
    example("GetUserUseCase", "Fetches a user")
    layout { "domain" / "*UseCase".ktFile() }
}
```

```sh
./gradlew :architecture-test:katachiDocs
```

## Example 2: fail a test when the committed pages are out of date

```kt
import me.tbsten.katachi.docs.DocumentationMode
import me.tbsten.katachi.docs.GenerateDocumentation
import me.tbsten.katachi.processor.process

projectArchitecture.process(
    GenerateDocumentation,
    GenerateDocumentation.Args(outputDir = "docs/architecture", mode = DocumentationMode.Check),
).getOrThrow()
```

# Package me.tbsten.katachi.dsl

The `architecture { }` DSL itself: groups, roles, `layout { }`, constraints and the metadata a
definition carries. It also holds `FileSelection` — which files a check walks, chosen with
`files = gitTracked()` or `files = wholeTree()` — and the exceptions raised when that choice
cannot be applied.

## Example 1: groups, roles and what is said about them

A role is one kind of file. A group gathers roles, and groups nest. Declaring one inside the block
registers it; there is no separate list to add it to.

```kt
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

val projectArchitecture = architecture {
    "Readme".role { layout { "README.md".file() } }
    "Domain".group {
        title = "Domain"
        "UseCase".role {
            summary = "A single app-specific behavior that happens on a screen"
            example("GetUserUseCase", "Fetches a user")
            layout { "domain" / "useCase" / "*UseCase.kt".file() }
        }
        "Model".group { "ValueObject".role { layout { "domain" / "model" / "*.kt".file() } } }
    }
}
```

## Example 2: the vocabulary of layout { }

A path is written from the project root. `*` matches within one level, `**` matches any number of
levels.

```kt
layout {
    ".gitignore".file()                        // <root>/.gitignore
    "gradle" { "libs.versions.toml".file() }   // a block walks down one directory
    "src" / "main" / "kotlin" / "*.kt".file()  // `/` joins levels on one line
    "feature" / "*" / "src" / "**" / "*ViewModel.kt".file()
    "docs" { anyFile() }                       // anything directly inside docs/
    "build".ignore()                           // stop checking below build/
    "CHANGELOG.md".file().optional()           // allowed, and not reported when it is missing
}
```

## Example 3: ask something of the files a role covers

```kt
import me.tbsten.katachi.dsl.FileConstraintFailure

"UseCase".role {
    layout { "domain" / "useCase" / "*UseCase.kt".file() }
    fileConstraint("leaves no TODO") { subject ->
        subject.files
            .filter { "TODO" in subject.textOf(it) }
            .map { FileConstraintFailure(it) }
    }
}
```

The block is stored, not run: `assert(FileConstraintCheck())` evaluates it. `katachi-konsist` and
`katachi-konture` add `konsist { }`, `ktFileContent { }` and `konture { }` on top of this one.

# Package me.tbsten.katachi.dsl.files

The small file system abstraction a check walks a project through, real or in-memory: the
extension point a custom `FileSelection` is written against, together with the path and project
root types it speaks in.

## Example 1: choose the files a check walks yourself

A `FileSelection` wraps the tree it is handed and hides what the check should never see.

```kt
import me.tbsten.katachi.dsl.FileSelection
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.dsl.files.KatachiFileSystem
import me.tbsten.katachi.dsl.files.ProjectRoot

object WithoutGeneratedFiles : FileSelection {
    override fun fileSystemFor(delegate: KatachiFileSystem, projectRoot: ProjectRoot): KatachiFileSystem =
        object : KatachiFileSystem by delegate {
            override fun list(directory: FsPath): List<FsPath> =
                delegate.list(directory).filterNot { it.name.endsWith(".generated.kt") }
        }
}

val projectArchitecture = architecture {
    files = WithoutGeneratedFiles
    "Domain".group { "UseCase".role { layout { "domain" / "*UseCase.kt".file() } } }
}
```

## Example 2: build a path and read it back

```kt
import me.tbsten.katachi.dsl.files.FsPath

val buildScript = FsPath.of("/repo") / "app/build.gradle.kts"
buildScript.name                              // build.gradle.kts
buildScript.parent?.value                     // /repo/app
buildScript.relativeTo(FsPath.of("/repo"))    // app/build.gradle.kts
```

# Package me.tbsten.katachi.dsl.gradle

DSL vocabulary for a Gradle multi-module project: module discovery, source sets, and the
`"Gradle"` group every build has.

## Example 1: declare the files every Gradle build has

`gradle()` declares the wrapper, the settings script, a build script per module, `gradle.properties`
and the version catalogs, as roles of a group named `Gradle`. The block adds roles of the project's
own to that group.

```kt
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.gradle.gradle

val projectArchitecture = architecture {
    gradle {
        "DependencyVerification".role {
            layout { "gradle/verification-metadata.xml".file() }
        }
    }
}
```

## Example 2: write a path through a source set

```kt
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.mainSourceSet
import me.tbsten.katachi.dsl.gradle.sourceSet
import me.tbsten.katachi.dsl.gradle.testSourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile

layout {
    "core/domain" / mainSourceSet / kotlin / "com/example/domain" / "*UseCase".ktFile()   // src/main/kotlin
    "core/domain" / testSourceSet / kotlin / "com/example/domain" / "*Test".ktFile()      // src/test/kotlin
    "shared" / "commonMain".sourceSet / kotlin / "com/example/shared" / "*".ktFile()      // src/commonMain/kotlin
}
```

# Package me.tbsten.katachi.dsl.kotlin

File name helpers written on top of the core DSL, such as `ktFile()`, as a worked example of the
kind of utility layer a project writes for itself.

## Example 1: name a Kotlin file without its extension

`"GetUserUseCase".ktFile()` is `"GetUserUseCase.kt".file()`, and `"build.gradle".ktsFile()` is
`"build.gradle.kts".file()`.

```kt
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.kotlin.ktsFile

layout {
    "settings.gradle".ktsFile()
    "app" / "src/main/kotlin/com/example" {
        "MainActivity".ktFile()
        "*Screen".ktFile()
    }
}
```

## Example 2: a helper of the same kind, written by a project for itself

```kt
import me.tbsten.katachi.dsl.LayoutFile
import me.tbsten.katachi.dsl.LayoutScope

context(layoutScope: LayoutScope)
fun String.sqlFile(): LayoutFile {
    val name = this
    return with(layoutScope) { "$name.sql".file() }
}
```

# Package me.tbsten.katachi.dsl.toolchain

DSL vocabulary for a Kotlin Toolchain project (JetBrains' `kotlin` command, which builds from
`project.yaml` and `module.yaml` instead of Gradle build scripts): the `"KotlinToolchain"` group
every such project has. Experimental.

## Example 1: declare the files every Kotlin Toolchain project has

`kotlinToolchain()` declares the wrapper scripts, `project.yaml`, a `module.yaml` per module,
module templates, `plugin.yaml` of local plugins and the version catalog, as roles of a group named
`KotlinToolchain`. A module has no `src/main/kotlin`: its sources sit directly in `src`.

```kt
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.toolchain.kotlinToolchain

val projectArchitecture = architecture {
    kotlinToolchain()
    "Service".role {
        layout { "app/src/com/example/service" / "*Service".ktFile() }
    }
}
```

# Package me.tbsten.katachi.filecontent

The vocabulary of a content block (`allow`, `required`, `string()`, `obj { }`, ...), and the pieces
a format module such as `katachi-json` uses to turn it into a `fileConstraint { }`. Experimental
(`@ExperimentalKatachiApi`): its shape can still change between releases.

# Package me.tbsten.katachi.processor

The extension point a definition is read through: something that takes an
[ArchitectureProcessContext][me.tbsten.katachi.processor.ArchitectureProcessContext] and answers
with a `Result`, the way both the check and documentation generation do.

## Example 1: read the definition and the files once, inline

```kt
import me.tbsten.katachi.processor.process

val filesOfEachRole: Map<String, List<String>> = projectArchitecture.process { context ->
    context.roles.associate { it.qualifiedName to context.filesOf(it) }
}
```

## Example 2: a processor with arguments of its own

```kt
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import me.tbsten.katachi.processor.ArchitectureProcessContext
import me.tbsten.katachi.processor.ArchitectureProcessor
import me.tbsten.katachi.processor.process

object CountRoles : ArchitectureProcessor<CountRoles.Args, Int> {
    override val argsSerializer: KSerializer<Args> = Args.serializer()

    override fun process(context: ArchitectureProcessContext<Args>): Result<Int> = runCatching {
        context.roles.count { it.name.startsWith(context.args.prefix) }
    }

    @Serializable
    data class Args(val prefix: String = "")
}

val count: Int = projectArchitecture.process(CountRoles, CountRoles.Args(prefix = "Get")).getOrThrow()
```

## Example 3: register it, and run it as a Gradle task

```kts
// architecture-test/build.gradle.kts
katachi {
    processors {
        register("countRoles", "com.example.processors.CountRoles")
    }
}
```

```sh
./gradlew :architecture-test:katachiCountRoles --arg prefix=Get
```

# Package me.tbsten.katachi.report

Writes the violations of a check as a SARIF 2.1.0 file, so that GitHub code scanning or reviewdog
can show them on a pull request. `assert()` writes one by itself when `-Dkatachi.report.sarif` is
given.

## Example 1: let assert() write the file

With the Gradle plugin, one setting hands `-Dkatachi.report.sarif` to every `Test` task of the
module. The file goes to `build/reports/katachi/katachi.sarif`.

```kts
// architecture-test/build.gradle.kts
katachi {
    report {
        sarif = true
    }
}
```

## Example 2: convert violations you already hold

```kt
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.files.FsPath
import me.tbsten.katachi.report.SarifContext
import me.tbsten.katachi.report.toSarif

val sarif: String = projectArchitecture.validate()
    .toSarif(SarifContext(projectRoot = FsPath.of("/w/repo")))
```

# Package me.tbsten.katachi.template

Writes the files a role's `template { }` produces into the project.

## Example 1: give a declared file a template

`capture("name")` names a wildcard of the path, so one `--arg name=...` decides both where the file
goes and what it holds.

```kt
import me.tbsten.katachi.dsl.template

"Domain".group {
    "UseCase".role {
        layout {
            "domain" / "useCase" / "${capture("name")}UseCase.kt".file()
                .template {
                    val name = captureValue("name")
                    "interface ${name}UseCase"
                }
        }
    }
}
```

## Example 2: generate the file where the definition says it belongs

```sh
./gradlew :architecture-test:katachiTemplate --arg template=Domain.UseCase --arg name=GetUser
# writes domain/useCase/GetUserUseCase.kt
```

## Example 3: list the templates a definition has, then explain one

```sh
./gradlew :architecture-test:katachiTemplates
./gradlew :architecture-test:katachiTemplates --arg template=Domain.UseCase
```

# Package me.tbsten.katachi.util

Small helpers for writing a processor, such as `runCatchingScoped`. They are experimental, as the processor API is.

## Example 1: report everything that is wrong, not only the first

`failure(...)` records a problem and lets the block carry on. The `Result` then fails with every
recorded problem as a suppressed exception.

```kt
import me.tbsten.katachi.processor.process
import me.tbsten.katachi.util.runCatchingScoped

val result: Result<Int> = projectArchitecture.process { context ->
    runCatchingScoped {
        for (role in context.roles) {
            if (context.filesOf(role).isEmpty()) failure(IllegalStateException("${role.qualifiedName} has no file"))
        }
        context.roles.size
    }
}

result.exceptionOrNull()?.suppressed?.forEach { println(it.message) }
```
