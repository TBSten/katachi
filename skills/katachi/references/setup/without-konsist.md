# A setup without Konsist (the placement of files only)

The user does not want `katachi-konsist`: no `ktFileContent { }`, no rule on what a file contains. What changes in the setup:

- `katachi scaffold --package … --no-konsist`.
- No file imports `me.tbsten.katachi.konsist.…`. The header of a Role or group file is the `@file:OptIn` line, the `package`, `me.tbsten.katachi.ExperimentalKatachiApi` and the three `me.tbsten.katachi.dsl.*`, `.dsl.gradle.*`, `.dsl.kotlin.*` imports. `ProjectArchitecture.kt` loses the `katachiDefinition` import and call, and calls `gradle()` (`import me.tbsten.katachi.dsl.gradle.gradle`) and the groups.
- Write no constraint, a `fileConstraint` neither: the test would fail with `[UncheckedFileConstraint]`. A rule of the documents on contents is recorded as a rule with `by: "none"` and named in the final message as not checked.
- The page you came from ends this setup as it ends the others: its commands `roles`, `merge`, `done all` and `left` (section 6 of small-project.md). In `report.roles`, such a rule is `{ "text": …, "by": "none", "how": "not checked: no Konsist" }` on its Role; `left` asks for them while no Role has one.
- What proves that the check fails is two files, a stray one and one of a Role in another Role's place (no line in a build file: nothing reads it).
- In place of `katachiDefinition(…)`, the files of the verification module get a group of your own, with `documented = false` (they are tool configuration), called from `ProjectArchitecture.kt` like the others (`architectureTestGroup()`). Shown in one block here; write one file for each Role and for the group, as everywhere else:

```kotlin
"ArchitectureTest".group {
    documented = false
    "ArchitectureDefinitionEntry".role {
        summary = "The entry of the katachi definition: the architecture { } that gathers every group"
        layout {
            "architecture-test" / testSourceSet / kotlin / "**" / "ProjectArchitecture".ktFile()
        }
    }
    "ArchitectureDefinitionTest".role {
        summary = "The test that runs the katachi definition"
        layout {
            "architecture-test" / testSourceSet / kotlin / "**" / "ProjectArchitectureTest".ktFile()
        }
    }
    "RoleDefinition".role {
        summary = "One <Name>Role.kt per Role, split out of architecture { }"
        layout {
            "architecture-test" / testSourceSet / kotlin / "**" / "*Role".ktFile()
        }
    }
    "GroupDefinition".role {
        summary = "One <Name>Group.kt per group, split out of architecture { }"
        layout {
            "architecture-test" / testSourceSet / kotlin / "**" / "*Group".ktFile()
        }
    }
}
```

Read `"architecture-test"` as the verification module's directory. The `"**"` takes the group directories, and the name patterns keep these Roles from being catch-alls. A file of another shape there (a helper with shared `val`s, say) gets a Role of its own rather than a `"*"`.
