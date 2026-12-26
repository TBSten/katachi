# When there is no `katachi` command

`checklist.py start`, or `katachi --version` of 0-1, found no command.

**Do not install anything yourself.** Ask the user, with the links below (`command -v brew kotlin` says which of the two is already there), and run `katachi --version` again once they are done. Do not invent another workaround either, such as looking for a jar to put in place.

**Nobody is there to answer: the setup ends here, with that question as your message.** Change nothing in the project and open no other page of this skill: none of them can be followed without the command.

**On macOS or Linux: ask for Homebrew** (the first choice there, also where Homebrew itself is still to be installed).

```sh
brew install tbsten/tap/katachi    # Kotlin comes with it
```

- Homebrew itself: https://brew.sh/ (on Linux, Homebrew on Linux: https://docs.brew.sh/Homebrew-on-Linux)
- The katachi command: https://tbsten.github.io/katachi/guides/cli-and-script/cli/

If `katachi` then prints `kotlin is not on PATH` (ja: `kotlin が PATH にありません`), ask for `brew install kotlin`.

**On Windows: ask for Scoop.**

```powershell
winget install JetBrains.Kotlin.Compiler    # katachi depends on the kotlin command; skip this if kotlin is already there
scoop bucket add tbsten https://github.com/TBSten/homebrew-tap
scoop install tbsten/katachi
```

- Scoop itself: https://scoop.sh/
- The katachi command: https://tbsten.github.io/katachi/guides/cli-and-script/cli/
- Run `gradlew.bat` where these steps say `./gradlew`, and save its output as a log as [run-the-check](../run-the-check/README.md) says.

**Elsewhere (Homebrew and Scoop cannot be used, such as Alpine or a Windows without Scoop, or the user wants neither): ask for the Kotlin command line compiler, and run katachi as a Kotlin script.** The `katachi` command is only a launcher for a Kotlin script that pulls `katachi-script` from Maven Central, so the same script run with `kotlin` does everything it does.

- The Kotlin command line compiler (SDKMAN!, the zip from GitHub releases, and so on): https://kotlinlang.org/docs/command-line.html
- katachi-script (running katachi from `*.main.kts`): https://tbsten.github.io/katachi/guides/cli-and-script/katachi-script/

Once `kotlin -version` works, pick the working directory as in 0-2 (only its place: run `mkdir -p <workdir>/tmp`, copy nothing yet) and write this script there. `<version>` is the latest release on https://github.com/TBSten/katachi/releases without its `v`.

```kotlin
// <workdir>/tmp/katachi.main.kts
@file:DependsOn("me.tbsten.katachi:katachi-script:<version>")

me.tbsten.katachi.script.main(args)
```

From here on, **read every `katachi …` in these steps as `kotlin <workdir>/tmp/katachi.main.kts …`**, with the same arguments (`kotlin <workdir>/tmp/katachi.main.kts --version` is the first check of 0-1). Write that line into `<workdir>/tmp/katachi-command.txt`, so that a later session runs katachi the same way (with `JAVA_HOME=<path>` in front, if the JDK paragraph of [0-1](step0/0-1-permissions.md) has you add it). Three differences from the `katachi` command:

- `kotlin` takes every argument that starts with `-D`, `-J` or `@` for itself, even after the script. Put `katachi-escaped:` in front of such an argument (`… scaffold --package katachi-escaped:@Foo`); katachi removes it.
- The first run downloads katachi-script and compiles the script, so it takes a while. Later runs use the cache.
- On Windows, run `gradlew.bat` where these steps say `./gradlew`, and save its output as a log as [run-the-check](../run-the-check/README.md) says.
