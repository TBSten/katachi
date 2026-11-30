package me.tbsten.katachi.test.check

import me.tbsten.katachi.dsl.kotlin.ktFile

val scanFailureDefinition = layoutArchitecture {
    "src" {
        "App".ktFile()
        "Missing".ktFile()
    }
}

val scanFailureTree = repositoryOf {
    "src" {
        "App.kt"()
        "Broken.kt"()
        "notes.md"()
        "other.md"()
    }
}

val brokenFile = "/repo/src/Broken.kt"
