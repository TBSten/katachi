[katachi-sample-android](../README.md) / [Architecture definition](README.md)

# Role definition

One `<Name>Role.kt` per role: the extension function that declares it, and the private parts only it uses

A role is an extension function on `DeclarationContainerScope`, named after the file without
`Role` (`DslRole.kt` declares `dsl()`, or a name starting with `dsl` where that one is taken,
as `GradleRole.kt` declares `gradleModule()` beside katachi's own `gradle()`). What only that role needs stays `private` in the
same file. The function carries no modifier such as `inline`: katachi captures the
declaration site from the stack, and an inlined frame would point at a line nobody wrote.

## Placement

| Path | When to use |
|---|---|
| `architecture-test/src/test/kotlin/com/example/sample/**/*Role.kt` |  |
| `architecture-test/src/test/kotlin/com/example/sample/<group>/<name>Role.kt` |  |

## Constraints

- [ktFileContent](#kotlin-file-content)

## Kotlin file content

Example: `ActivityEntrypointRole.kt`

| Package |
|---|
| (the file's directory) |

| Import | |
|---|---|
| `**` | optional |

| File annotation | |
|---|---|
| `@file:OptIn` | optional |
| `@file:Suppress` | optional |

| Declaration | |
|---|---|
| `fun DeclarationContainerScope.activityEntrypoint*()` | required |
| `private` (anything) | optional |
