# Module katachi-script

The logic behind the `katachi` command. `katachi.main.kts` pulls this artifact in with
`@file:DependsOn` and calls `main`. Every subcommand is written here: `scaffold`, `lint` and `doctor`.

The same subcommands can be written in Kotlin: `katachi.scaffold`, `katachi.lint` and
`katachi.doctor` build the command line a shell would take, option by option, and `execute()` runs
it. A `*.katachi.kts` file is the shortest way to write one, and the steps that set a project up
can then be committed and run again.

## Example 1: the steps that set a project up, as a script

```kt
// setup.katachi.kts
defaultPackage = "com.example.app"

executeCommands(
    katachi.doctor.lang(ja),
    katachi.scaffold.`test-framework`(kotest),
)
```

```sh
katachi setup.katachi.kts
```

The script runs the same thing as these two lines in a shell, and stops at the first one that fails.

```sh
katachi doctor --lang ja
katachi scaffold --package com.example.app --test-framework kotest
```

## Example 2: the same from a plain .main.kts

A `*.katachi.kts` is run by the `katachi` command. A `.main.kts` runs with `kotlin` alone, and
writes out what a `*.katachi.kts` leaves unsaid: the dependency, the import and the `Katachi`
value.

```kt
// setup.main.kts
@file:DependsOn("me.tbsten.katachi:katachi-script:<version>")

import me.tbsten.katachi.script.*

val katachi = Katachi(defaultPackage = "com.example.app")

executeCommands(
    katachi.doctor.lang(ja),
    katachi.scaffold.`test-framework`(kotest),
)
```

# Package me.tbsten.katachi.script

The entry point `main(args)`, and what a script types to build a `katachi` command: `Katachi`,
one entry point per subcommand (`katachi.scaffold`, `katachi.lint`, `katachi.doctor`),
`commands` / `executeCommands`, and the bare names of option values (`kotest`, `ja`, ...). The
subcommands themselves, their option specs, the working directory lookup and the edits to the
user's Gradle files are internal.

## Example 1: build a command, print it and run it

A method is named after the option it adds, as `katachi scaffold --help` lists them, so an option
with a `-` in its name is written in backticks.

```kt
import me.tbsten.katachi.script.*

val command = Katachi().scaffold.`package`("com.example.app").`test-framework`(kotest)
println(command) // katachi scaffold --package com.example.app --test-framework kotest
val status: Int = command.execute()
```

## Example 2: give every command the same defaults

What `Katachi(...)` takes is put on every command that has the option, so it is written once.

```kt
import me.tbsten.katachi.script.*

val katachi = Katachi(defaultPackage = "com.example.app", moduleDir = "architecture-test", lang = ja)

println(commands(katachi.doctor, katachi.scaffold, katachi.lint))
// katachi doctor --lang ja
// katachi scaffold --package com.example.app --module-dir architecture-test
// katachi lint --module-dir architecture-test
```

## Example 3: run several commands, and end the script with their status

```kt
// check.katachi.kts
defaultPackage = "com.example.app"

val status = executeCommands(
    katachi.doctor,
    katachi.scaffold.`dry-run`(),
    katachi.lint,
)
kotlin.system.exitProcess(status)
```

A command that fails ends the run: the ones after it are not started, and its exit code is the
status.

## Example 4: the entry point the `katachi` command itself runs

```kt
// katachi.main.kts
@file:DependsOn("me.tbsten.katachi:katachi-script:<version>")

me.tbsten.katachi.script.main(args)
```

# Package me.tbsten.katachi.script.command

The commands the entry points return: one builder per subcommand (`ScaffoldCommand`,
`LintCommand`, ...), the `KatachiCommand` they all are, and the `CommandRunner` that runs them. A script rarely names the
builders: it chains their methods from `katachi.<subcommand>` and calls `execute()`.

## Example 1: chain the options of one subcommand

Each method returns a new command, and calling one twice keeps the last value.

```kt
katachi.scaffold
    .`package`("com.example.app")
    .`module-dir`("architecture-test")
    .`test-framework`(kotest)
    .deps(catalog)
    .`dry-run`()
    .execute()
```

## Example 2: write out a subcommand or an option this version has no method for

```kt
katachi.command("doctor", "--lang", "en").execute()
katachi.lint.arg("--some-new-option", "value").execute()
```

## Example 3: run the `katachi` on the PATH instead of in this JVM

By default a command runs in the JVM of the script, with the same `katachi-script` the script
depends on.

```kt
import me.tbsten.katachi.script.Katachi
import me.tbsten.katachi.script.command.CommandRunner

val katachi = Katachi(runner = CommandRunner.subprocess())
```

# Package me.tbsten.katachi.script.option

The values an option takes when it has a fixed set of them (`Lang`, `TestFramework`, ...). Most
have bare names in `me.tbsten.katachi.script`, so a script writes `kotest` rather than
`TestFramework.Kotest`.

## Example 1: the bare name and the enum entry are the same value

```kt
import me.tbsten.katachi.script.*
import me.tbsten.katachi.script.option.DependencyStyle
import me.tbsten.katachi.script.option.Lang
import me.tbsten.katachi.script.option.TestFramework

katachi.scaffold.`test-framework`(kotest)
katachi.scaffold.`test-framework`(TestFramework.Kotest) // the same

katachi.scaffold.deps(catalog)
katachi.scaffold.deps(DependencyStyle.Catalog)          // the same

katachi.doctor.lang(ja)
katachi.doctor.lang(Lang.Ja)                            // the same
```

# Package me.tbsten.katachi.script.error

What a command throws instead of running, such as a required option left out.

## Example 1: a scaffold that was never given its package

`--package` is required. It is checked by `execute()`, not while the command is built, and the
message names the line of the script that built the command.

```kt
import me.tbsten.katachi.script.Katachi
import me.tbsten.katachi.script.error.KatachiMissingCommandOptionException
import me.tbsten.katachi.script.scaffold

try {
    Katachi().scaffold.execute()
} catch (cause: KatachiMissingCommandOptionException) {
    println(cause.option) // --package
}
```
