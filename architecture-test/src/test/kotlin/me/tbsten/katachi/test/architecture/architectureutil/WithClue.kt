package me.tbsten.katachi.test.architecture.architectureutil

import io.kotest.assertions.withClue

/** `withClue(clue) { ... }` を `{ ... }.withClue(clue)` と後ろに書けるようにする。 */
fun <T> (() -> T).withClue(clue: Any?): T = withClue(clue, this)
