package me.tbsten.katachi.dsl.internal

import me.tbsten.katachi.dsl.FileConstraint

// A constraint that carries the block it was written with. The format blocks (`jsonFileContent { }`,
// `yamlFileSchema(...)` and the rest) all end in one lambda of :katachi, so their class name cannot
// say which block the user wrote; without this a message would call every one of them `fileConstraint { }`.
internal class KindedFileConstraint(
    // The name of the block, as the definition JSON calls the backend: `jsonFileContent`.
    val kind: String,
    // The block as a message writes it: `jsonFileContent { }`, `jsonFileSchema(...)`.
    val spelling: String,
    private val check: FileConstraint,
) : FileConstraint by check {
    // The constraint the block made, for a check that asks what another block of the role reads.
    val inner: FileConstraint get() = check
}
