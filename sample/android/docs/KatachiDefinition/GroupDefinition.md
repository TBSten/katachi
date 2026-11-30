[katachi-sample-android](../README.md) / [Architecture definition](README.md)

# Group definition

One `<Name>Group.kt` per group, in the directory named after the group, listing the roles it is made of

A group is an extension function on `DeclarationContainerScope` that calls the role
functions, so a role moves into another group by moving its file. The function is named
after the file (`DomainGroup.kt` declares `domainGroup()`, or `domainLayerGroup()` where
that name is taken) and is the only function in it.
A property such as a document section the group fills in may sit beside it.

## Placement

| Path | When to use |
|---|---|
| `architecture-test/src/test/kotlin/com/example/sample/**/*Group.kt` |  |
| `architecture-test/src/test/kotlin/com/example/sample/<dir>/<name>Group.kt` |  |

## Constraints

- [ktFileContent](#kotlin-file-content)

## Kotlin file content

Example: `AppGroup.kt`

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
| `fun DeclarationContainerScope.app*Group()` | required |
| `(val or var) *` | optional |
| `private` (anything) | optional |
| `internal fun *(...)` | optional |
| `enum class *` | optional |

### Members of `enum class *`

| Member | |
|---|---|
| `entry *` | optional |
| `val *` | optional |
