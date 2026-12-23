# The verification module's Roles without the konsist backend

Without the konsist backend, write the group by hand, with `documented = false` (they are tool configuration, as in 1-2):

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

Read `"architecture-test"` as `meta.moduleDir`. One Role per kind of file, as everywhere else: the entry `ProjectArchitecture.kt`, the `ProjectArchitectureTest.kt` that scaffold writes, and the `<Role>Role.kt` / `<Group>Group.kt` files that 3-3 splits the definition into (the `"**"` takes the group directories). The name patterns keep these Roles from being catch-alls ("Do not stop at placement"). A file of another shape there (a helper with shared `val`s, say) gets a Role of its own rather than a `"*"`.
