# sample/kotlin-toolchain

## What this sample is

A prototype of katachi on the [Kotlin Toolchain](https://kotlin-toolchain.org/) (JetBrains' `kotlin`
command, which builds from `project.yaml` / `module.yaml` instead of Gradle build scripts).

The Kotlin Toolchain cannot use a Gradle plugin, so [`katachi-plugin/`](katachi-plugin) does here
what the katachi Gradle plugin (`id("me.tbsten.katachi")`) does for a Gradle build. The Kotlin
Toolchain (0.15) has no way to publish a plugin yet, so the plugin is a module of the project that
uses it: to try it in a project of your own, copy `katachi-plugin/` and list it in `project.yaml`.

| Directory | What it holds |
|---|---|
| [`katachi-plugin/`](katachi-plugin) | The plugin: generates the entry point and adds the `katachi<Key>` commands |
| [`architecture-test/`](architecture-test) | The definition (`src/`) and the test that checks the project against it (`test/`) |
| [`app/`](app) | The app the definition describes |
| [`docs/`](docs/README.md) | Written by `./kotlin do katachiDocs` |

## From the Gradle plugin to the Kotlin Toolchain

| Gradle | Kotlin Toolchain |
|---|---|
| `plugins { id("me.tbsten.katachi") }` | `katachi-plugin` in `project.yaml`, and `plugins: katachi: enabled: true` in `module.yaml` |
| `katachi { architecture = "..." }` | `plugins: katachi: architecture: ...` |
| `processors { register("key", "Class") }` | `plugins: katachi: processors: { key: Class }` |
| `processors { docs { outputDir = ... } }`, `args("key") { }` | `plugins: katachi: args: { docs: { outputDir: ../docs } }` |
| `./gradlew :architecture-test:test` | `./kotlin test -m architecture-test` |
| `./gradlew :architecture-test:katachiDocs` | `./kotlin do katachiDocs` |
| `katachiTemplate --arg template=X --arg name=Y` | `KATACHI_ARGS="template=X name=Y" ./kotlin do katachiTemplate` |
| `katachiProcessors --processor=a,b` and `katachi<Key>` of a registered processor | `KATACHI_PROCESSORS=a,b ./kotlin do katachiProcessors` |
| `test -Dkatachi.baseline.update=true` | `./kotlin test -m architecture-test --jvm-args=-Dkatachi.baseline.update=true` |
| `katachi { report { sarif = true } }` | `settings: jvm: test: systemProperties` in `module.yaml` (not wired in this sample) |
| `gradle { }` in the definition | `kotlinToolchain { }` |

What differs from a Gradle build:

- The definition lives in `architecture-test/src`, not in `test`. A plugin can read a module's
  runtime classpath but not its test classpath.
- `./kotlin do <command>` takes no arguments, so an argument of one run comes from the
  environment: `KATACHI_ARGS` (`name=value` pairs separated by whitespace) or `KATACHI_ARG_<name>`
  (one argument, for a value with spaces).
- Commands are fixed in `plugin.yaml`, so a processor of the project's own has no `katachi<Key>`
  command. It runs through `katachiProcessors`.

## How to run

The sample reads katachi from Maven Local at version `0.0.0-LOCAL`, so that it runs against this
working tree. `.github/scripts/check-sample-kotlin-toolchain.sh` at the repository root publishes it
and runs what CI runs. By hand:

```sh
# at the repository root: publish this working tree's katachi to Maven Local
./gradlew :katachi:publishToMavenLocal -Pkatachi.skipSigning -Pkatachi.publishVersion=0.0.0-LOCAL

cd sample/kotlin-toolchain

# Check file placement (and the app's own test)
./kotlin test

# Generate the documentation into docs/ from the definition
./kotlin do katachiDocs

# Fail when docs/ is older than the definition (what CI runs)
KATACHI_ARGS="mode=check" ./kotlin do katachiDocs

# List the templates, then write app/src/com/example/service/ReportService.kt
./kotlin do katachiTemplates
KATACHI_ARGS="template=App.Service name=Report" ./kotlin do katachiTemplate

# Which role a file belongs to
KATACHI_ARGS="path=app/src/com/example/service/TaskService.kt" ./kotlin do katachiResolveRole

# Processors registered in architecture-test/module.yaml, in one JVM
KATACHI_PROCESSORS=layout,fileConstraint ./kotlin do katachiProcessors

# Rebuild katachi-baseline.json from the violations that exist now
./kotlin test -m architecture-test --jvm-args=-Dkatachi.baseline.update=true
```

`app/src/com/example/service/LegacyTaskCounter.kt` is not `*Service.kt`. It is left in on purpose,
held back by [`katachi-baseline.json`](katachi-baseline.json).

## Not covered yet

- The IDE plugin and the `katachi` CLI still look for a Gradle build.
- `katachiDefinition()` of katachi-konsist assumes `src/test/kotlin`, so this sample writes the
  roles of its definition by hand.
- Processors run on the JRE of the Kotlin Toolchain itself, not on the JDK the module is built with.
