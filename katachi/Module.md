# Module katachi

The DSL to declare a project's architecture, the check that walks a real project against that
definition, and the processor that turns the same definition into generated documentation or
generated code.

# Package me.tbsten.katachi

Markers and the exception bases every other package builds on: the two opt-in annotations, and
the three roots of katachi's exception hierarchy.

# Package me.tbsten.katachi.automerge

`katachiAutoMerge`: judges whether a git diff needs a human review, from the roles it touches and
`autoMerge` — whether a change to a group or a role may be merged without one — and writes the
verdict as JSON for a CI job to read. It holds the processor behind the task, `autoMerge`, the
verdict and the exceptions raised when an `allow` name or the output cannot be used.

# Package me.tbsten.katachi.check

The entry points that turn an [Architecture][me.tbsten.katachi.dsl.Architecture] and a project
into a pass or a failure — `assert`, `validate`, the `layout { }` check and the check that evaluates
`fileConstraint { }` blocks — and what they find while they walk a project: a violation, its kind
and severity, and the warnings a definition can carry on its own.

# Package me.tbsten.katachi.diff

`katachiDiff`: writes which groups and roles a git diff touched, as HTML and Markdown, so a
reviewer sees which part of the architecture a change lands in, and as JSON and YAML, for a script
to read. It holds the processor behind the
task, `diffWeight` — how much a change in a group or a role counts — and the exceptions raised
when the refs, the pull request or a weight cannot be used.

# Package me.tbsten.katachi.docs

Writes the role reference of a definition to disk, as Markdown.

# Package me.tbsten.katachi.dsl

The `architecture { }` DSL itself: groups, roles, `layout { }`, constraints and the metadata a
definition carries. It also holds `FileSelection` — which files a check walks, chosen with
`files = gitTracked()` or `files = wholeTree()` — and the exceptions raised when that choice
cannot be applied.

# Package me.tbsten.katachi.dsl.files

The small file system abstraction a check walks a project through, real or in-memory: the
extension point a custom `FileSelection` is written against, together with the path and project
root types it speaks in.

# Package me.tbsten.katachi.dsl.gradle

DSL vocabulary for a Gradle multi-module project: module discovery, source sets, and the
`"Gradle"` group every build has.

# Package me.tbsten.katachi.dsl.kotlin

File name helpers written on top of the core DSL, such as `ktFile()`, as a worked example of the
kind of utility layer a project writes for itself.

# Package me.tbsten.katachi.processor

The extension point a definition is read through: something that takes an
[ArchitectureProcessContext][me.tbsten.katachi.processor.ArchitectureProcessContext] and answers
with a `Result`, the way both the check and documentation generation do.

# Package me.tbsten.katachi.report

Writes the violations of a check as a SARIF 2.1.0 file, so that GitHub code scanning or reviewdog
can show them on a pull request. `assert()` writes one by itself when `-Dkatachi.report.sarif` is
given.

# Package me.tbsten.katachi.template

Writes the files a role's `template { }` produces into the project.

# Package me.tbsten.katachi.util

Small helpers for writing a processor, such as `runCatchingScoped`. They are experimental, as the processor API is.
