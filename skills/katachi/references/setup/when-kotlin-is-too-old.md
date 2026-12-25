# When Kotlin is too old for katachi

If `doctor` warned something like "This project uses Kotlin 1.9.10 (read from file:///…/build.gradle.kts ). katachi needs Kotlin 2.2 or later" (ja: "このプロジェクトの Kotlin は 1.9.10 です（file:///…/build.gradle.kts から読みました）。katachi は Kotlin 2.2 以降が要ります"), first look at the file it names. If that file does not set the Kotlin version the project builds with (an included build or buildSrc that pins a Kotlin of its own, say), find the version the project's own modules use; when it is 2.2 or later, upgrade nothing: put it in `meta.kotlin` and pass it to `scaffold` in 2-1 with `--kotlin <version>`.

Otherwise, ask the user before starting the analysis in step 1. As it is, `scaffold` in 2-1 will stop, and the analysis up to that point is wasted. Upgrading Kotlin changes the existing build, so do not do it without the user's consent.

Once they agree, upgrade Kotlin to 2.2 or later. Kotlin Gradle Plugin 2.2 needs Gradle 7.6.3 or later, so if the warning says "Gradle needs upgrading too" (ja: "Gradle も上げる必要があります"), upgrade Gradle as well. Do that with `./gradlew wrapper --gradle-version <version>`, before upgrading Kotlin (the task runs in the existing build), rather than by editing `gradle/wrapper/gradle-wrapper.properties`: the task writes all four wrapper files for that version, as `gradle()` in 3-2 expects, while an edited file leaves a missing `gradlew.bat` missing, and the definition then needs `gradle(requireWrapper = false)`. Fixing build errors caused by the upgrade is also a change to the existing build, so tell the user what you will change before fixing them. Once `./gradlew` builds, run `katachi doctor` again, put the new version in `meta.kotlin`, and record the files you changed in `changedFiles` (0-3).

If the user decides not to upgrade, tell them that katachi cannot be installed in this project, and stop there. **When nobody can answer now, stop there too**: leave the build as it is, record the stop with the two commands below (no other page is needed for them), and end with the versions found, the ones needed, and the question whether to upgrade.

```sh
python3 <skill>/scripts/checklist.py <workdir>/check-list.html warn 0 "Kotlin 1.9.10 is too old for katachi (2.2 or later). Stopped before any change to the build"
python3 <skill>/scripts/checklist.py <workdir>/check-list.html merge <<'JSON'
{ "checklist": { "questions": [ { "id": "q1", "question": "Upgrade Kotlin to 2.2 or later, so that katachi can be installed?",
    "observed": "<the file that sets the version> sets Kotlin 1.9.10", "options": ["A. Upgrade Kotlin, then go on with the setup", "B. Do not install katachi"],
    "recommendation": "A. …" } ] } }
JSON
```

`left` then still lists the items of the steps that were not done: they stay open, and nothing of them is filled in or marked.
