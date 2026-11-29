[katachi-sample-kmp](../README.md)

# Testing support

Test doubles, the test code itself, the katachi architecture definition, the documents and snapshot written from it, and the ledger of shelved violations

The roles around testing: Fake (commonMain of `:testing`), Test (the tests of each
module), the roles of `:architecture-test` (DefinitionSections, ProjectArchitectureSpec, and the
processors package's CustomProcessor, ProcessorMetadata and ProcessorSpec),
GeneratedDocumentation (`docs/` at the root), LayoutSnapshot (`snapshots/` at the root)
and BaselineFile (`katachi-baseline.json` at the root, the ledger of shelved violations).

Keeping the architecture definition apart from Test is the main point of this group. The
definition is not test code. Its job is to describe the shape of the project, and the
test that checks it against the real directories is a single line. `:architecture-test`
holds several kinds of file (the entry, groups, roles, the one test, katachi's own specs,
custom processors), so each kind is a role and none of them has to be a catch-all. The
entry, the group and role files and the one test are declared by katachi-konsist's
`katachiDefinition()`, so those four roles are in the `KatachiDefinition` group, not here.

The definition sits in a dedicated `:architecture-test` module because this is KMP.
katachi is a JVM library, and the other modules of this build are KMP with only Android
and iOS, so there is no `commonTest` anywhere to hold the definition. Preparing one
`kotlin("jvm")` module is also the shape katachi recommends. Its package cannot be derived
from the module path (applied as is it would become `com/example/kmp/architectureTest`),
so the roles of this module write `com/example/kmp` directly.

Fake living in `commonMain` instead of `commonTest` is also a shape this group shows.
A test source set cannot be referenced from other modules, so code written for tests
sometimes has to sit in a production source set. `:testing` is a module cut out for that
purpose, and nothing in the app itself depends on it.

GeneratedDocumentation and LayoutSnapshot are separate from the definition roles for the
same reason. A person writes the definition, `katachiDocs` writes `docs/`, and
`:architecture-test:test` writes `snapshots/`. The places where you may edit by hand are
opposite, so merging them into one role would make it impossible to say which one to fix.
It is also an example of generated output outside `build/` still needing a role.

The generated files are kept apart from each other too, because their readers differ.
`docs/` is the page opened by someone who came to read the definition, and `snapshots/`
is the text seen by whoever reviews the diff of a changed definition.

| Role | Summary |
|---|---|
| [Fake](./Fake.md) | Fake implementations in the commonMain of :testing, used from the tests of other modules |
| [Test code](./Test.md) | The tests of each module. commonTest for KMP modules, src/test for pure Android / pure JVM modules |
| [Definition sections](./DefinitionSections.md) | DocumentSections.kt, the section headings every group and role writes through |
| [Architecture spec](./ProjectArchitectureSpec.md) | Tests that verify the definition and katachi itself, kept in src/test/kotlin of :architecture-test |
| [Custom processor](./CustomProcessor.md) | Processors a user adds beside the check katachi ships, kept in the processors package of :architecture-test |
| [Processor metadata](./ProcessorMetadata.md) | Owner.kt, the metadata key and property a custom processor reads, kept in the processors package |
| [Processor spec](./ProcessorSpec.md) | Tests of the custom processors, kept in the processors package of :architecture-test |
| [Generated documentation](./GeneratedDocumentation.md) | Markdown written from this definition and committed to the repository |
| [Layout snapshot](./LayoutSnapshot.md) | A record of this definition, flattened and written out in full. It exists so a person can review changes to the definition as a diff |
| [Baseline (ledger of held-back violations)](./BaselineFile.md) | A ledger that records violations already present when katachi was introduced and holds them back without failing the test |

## Placement in this group

```
testing/src/commonMain/kotlin/com/example/kmp/testing/Fake*.kt   Fake
app/android/src/test/kotlin/com/example/kmp/app/*{Spec,Test}.kt  Test code
architecture-test/src/test/kotlin/com/example/kmp/
  DocumentSections.kt                                            Definition sections
  *Spec.kt                                                       Architecture spec
  processors/
    *Processor.kt                                                Custom processor
    Owner.kt                                                     Processor metadata
    *Spec.kt                                                     Processor spec
docs/
  README.md                                                      Generated documentation
  **/*.md                                                        Generated documentation
snapshots/layout.txt                                             Layout snapshot
katachi-baseline.json                                            Baseline (ledger of held-back violations)
```

## Forbidden contents

- The code of the app itself. What is here is code "for tests" and the description of the project
