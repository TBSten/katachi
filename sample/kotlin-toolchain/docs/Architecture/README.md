[Kotlin Toolchain sample app](../README.md)

# Architecture definition

The files that describe this project to katachi, and what katachi writes from them

| Role | Summary |
|---|---|
| [Definition](./Definition.md) | `ProjectArchitecture.kt` and one file per group |
| [Architecture test](./ArchitectureTest.md) | The test that fails when a file does not match the definition |
| [Baseline](./Baseline.md) | The violations that were here before katachi, held back without failing the test |
| [Generated documentation](./GeneratedDocumentation.md) | Markdown that `./kotlin do katachiDocs` writes out of the definition |

## Placement in this group

```
architecture-test/
  src/com/example/architecture/
    ProjectArchitecture.kt                Definition
    *Group.kt                             Definition
  test/com/example/architecture/*Test.kt  Architecture test
katachi-baseline.json                     Baseline
docs/
  README.md                               Generated documentation
  **/*.md                                 Generated documentation
```
