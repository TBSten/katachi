### 0-1. Get all permissions up front

These steps repeat network access, file creation, and running Gradle many times over. Checking in every time would leave the user doing nothing but approving requests endlessly.

**Do not ask for permission in prose — actually run a harmless dummy of each.** The tool running you asks for permission per kind of command. Run each one once up front, and most of the real commands that follow are not asked about.

Run the following **from the Gradle root directory**, **one at a time, separately.** Do not join them into a single line — a single line only earns you one kind of permission.

```sh
# 1. Is the katachi command installed (the first run fetches its body from Maven Central, so it takes a few seconds)
katachi --version
```

```sh
# 2. Creating a file under the project
touch .katachi-probe && rm .katachi-probe
```

```sh
# 3. Running katachi (and checking Gradle's JDK and the project's Kotlin)
katachi doctor --lang en    # --lang ja for a user who works in Japanese
```

```sh
# 4. Running Gradle (a real build, so that the daemon and the downloads are allowed too)
./gradlew help --console=plain
```

**When 4 fails with `Could not connect to the Gradle daemon`,** you are in a sandbox without access to localhost. Run 4 again with the permission that lifts the sandbox, and from then on every `./gradlew` and `katachi lint` (it runs Gradle) too. The same goes for `curl` that cannot resolve a host.

When nobody is there to approve anything, skip 2. 1, 3 and 4 stay: they also tell you whether the setup can work.

`doctor` in 3 checks the version of the JDK that runs Gradle and the project's Kotlin version, and warns when `git` (recommended) is missing; when `git` is there, it prints nothing about it. **If anything falls short, it says so, with hints on how to fix it.** Pass that output on to the user, have them fix it, and run 3 again. Keep the `Kotlin:` line: 0-2 records it. **A Kotlin that is too old is the exception**: upgrading it changes the existing build, so set up the working directory first and then follow [../when-kotlin-is-too-old.md](../when-kotlin-is-too-old.md), right after `meta` is filled in (0-2); 4 can wait until then.

**When the project needs a JDK other than the one Gradle finds by itself** (`doctor` or 4 fails because of the JDK, or a plugin of the build needs 21, say), decide by what you did, not by what `doctor` prints. If you had to put `JAVA_HOME=<path>` in front of `katachi doctor` (3) yourself to get a JDK that works, put the same prefix in front of every `./gradlew` and `katachi` call from here on: shell variables do not persist across calls. Write it down too: once the working directory exists (0-2), put the prefixed command into `<workdir>/tmp/katachi-command.txt` (`JAVA_HOME=<path> katachi`, or `JAVA_HOME=<path> kotlin <workdir>/tmp/katachi.main.kts` without Homebrew or Scoop), so that a later session uses the same JDK. If the JDK comes from `org.gradle.java.home` in `gradle.properties` (the project's, or `~/.gradle/gradle.properties`), or from a `JAVA_HOME` that was already set in the environment your commands run in, add nothing. (`doctor`'s `Gradle's JDK: N (source)` says `JAVA_HOME` both for your prefix and for one already set, so the source alone does not tell you.)

Both the working directory and the verification module (`architecture-test/` by default) are created under the project root, so 2 earns permission for both. **The probes leave no trace.** Do not write a probe that creates a directory (an empty verification module directory left behind makes step 2's `scaffold` stop with "already exists" (ja: "がすでに存在します")).

**If any of them is blocked, tell the user what was refused.** Without 1 you cannot start, without 2 you cannot create files, without 3 you cannot run any of the steps below, and without 4 you cannot verify.

**When 1 cannot find `katachi`**, read [../without-the-katachi-command.md](../without-the-katachi-command.md): what to ask the user to install, and how to run katachi where neither Homebrew nor Scoop is available. Do not install anything yourself.

If all four pass, the bulk of the later commands (katachi, Gradle, files under the project) will not be asked about. Fetching the documentation (curl / WebFetch), `git`, `gh` and `python3` / `jq` are other kinds of command and may still be asked about once each: tell the user so, rather than promising that nothing more will be asked.

**Existing source code is never rewritten.** The only times you touch it are when fixing a build error unrelated to katachi in step 4, and during the implementation task in step 6-A. If you are going to fix an architecture violation itself in step 4, check with the user again at that point.

At this point the working directory does not exist yet. Record the check at the end of the next step, together.
