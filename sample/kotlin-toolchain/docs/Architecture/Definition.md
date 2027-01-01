[Kotlin Toolchain sample app](../README.md) / [Architecture definition](README.md)

# Definition

`ProjectArchitecture.kt` and one file per group

In `src`, not in `test`. The katachi plugin can read a module's runtime classpath but
not its test classpath, so a definition in `test` would be invisible to
`./kotlin do katachiDocs`.

## Placement

| Path | When to use |
|---|---|
| `architecture-test/src/com/example/architecture/ProjectArchitecture.kt` |  |
| `architecture-test/src/com/example/architecture/*Group.kt` |  |
