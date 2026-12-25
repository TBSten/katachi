package me.tbsten.katachi.test.resolve

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.resolve.ResolveRole
import me.tbsten.katachi.resolve.ResolvedPath
import me.tbsten.katachi.resolve.ResolvedRoles
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.check.repositoryOf
import me.tbsten.katachi.test.dsl.files.FakeFileSystem

/** Two roles overlapping on screens, an `anyFile()` directory, a root file and an ignored directory. */
internal val featureArchitecture: Architecture = architectureOf {
    "Feature".group {
        "Screen".role {
            title = "Screen"
            summary = "A screen of one feature"
            layout { "feature" / capture("feature") / "ui" / capture("feature") / "*Screen.kt".file() }
        }
        "Ui".role { layout { "feature" / "*" / "ui" / "*" / "*.kt".file() } }
        "Docs".role { layout { "feature" / "*" / "docs" { anyFile() } } }
    }
    "Root".role {
        layout {
            "README.md".file()
            "build".ignore()
        }
    }
}

/** Only the capture-bound role, so that a path whose levels disagree has no other role to fall into. */
internal val screenOnlyArchitecture: Architecture = architectureOf {
    "Feature".group {
        "Screen".role {
            layout { "feature" / capture("feature") / "ui" / capture("feature") / "*Screen.kt".file() }
        }
    }
}

internal val featureRepository: FakeFileSystem = repositoryOf {
    "README.md"()
    "feature" {
        "home" {
            "ui" { "home" { "HomeScreen.kt"(); "HomeCard.kt"() } }
            "docs" { "overview.md"() }
        }
    }
    "build" { "classes" { "Home.class"() } }
    "tools" { "release.sh"() }
}

internal fun Architecture.resolveAll(
    vararg path: String,
    fileSystem: FakeFileSystem = featureRepository,
): ResolvedRoles = process(ResolveRole, ResolveRole.Args(path = path.toList()), fileSystem).getOrThrow()

internal fun Architecture.resolve(path: String, fileSystem: FakeFileSystem = featureRepository): ResolvedPath =
    resolveAll(path, fileSystem = fileSystem).paths.single()

internal fun ResolvedPath.roleNames(): List<String> = roles.map { it.qualifiedName }

internal fun siteOf(architecture: Architecture, path: String, role: String): String =
    architecture.resolve(path).matches.first { it.role.qualifiedName == role }.declaredAt.toString()
