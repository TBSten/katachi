[Kotlin Toolchain sample app](../README.md)

# App

The command line app: where it starts, what it decides, and where its data comes from

| Role | Summary |
|---|---|
| [Entry point](./Entrypoint.md) | `main()`, which wires the Services together and prints the result |
| [Model](./Model.md) | The values the app talks about, with no behavior of their own |
| [Repository](./Repository.md) | Loads and saves models, hiding where they are kept |
| [Service](./Service.md) | One decision of the app, made from what the Repositories return |
| [Test](./Test.md) | Tests of the app, in the package of what they test |

## Placement in this group

```
app/
  src/com/example/
    Main.kt                     Entry point
    model/*.kt                  Model
    repository/*Repository.kt   Repository
    service/<name>Service.kt    Service
  test/com/example/**/*Test.kt  Test
```
