// (1) and (2) reach Konture's `internal` parser the same way `KontureParsing.kt`
// does, so that the assumptions are measured against the very members the backend calls.

@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package me.tbsten.katachi.test.konture

import io.github.baole.konture.ClassesRuleBuilder
import io.github.baole.konture.FileDeclaration
import io.github.baole.konture.FilesRuleBuilder
import io.github.baole.konture.Konture
import io.github.baole.konture.core.model.Severity
import io.github.baole.konture.core.model.Subject
import io.github.baole.konture.impl.PsiParser
import io.github.baole.konture.impl.psi.MapSymbolLookup
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import me.tbsten.katachi.test.fixture.fixtureProject

/**
 * What katachi is allowed to assume about Konture 1.0.1, measured rather than remembered.
 *
 * The backend parses each covered file with `PsiParser.parseFile` behind a `MapSymbolLookup`
 * of every `.kt` file the walk found, assembles a `ProjectGraph` with public constructors,
 * evaluates each rule builder's `check()` with `failOnSeverity = null`, and reads the violations
 * back by subject.
 * Every one of those steps rests on a fact about 1.0.1 pinned below; when Konture moves and one
 * of these goes red, the backend is what has to change, not the test.
 *
 * The numbers are the ones `.local/v0.3/konture/design.md` 5. uses.
 */
class KontureAssumptionsSpec : FreeSpec({
    "(1) PsiParser.parseFile は .kt を FileDeclaration にし、filePath は渡した File.absolutePath" {
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            // A non-canonical spelling, so that `absolutePath` and `canonicalPath` differ.
            val file = File(root, "src/../src/PublicThing.kt")

            val parsed = PsiParser.parseFile(file, null).shouldBeInstanceOf<FileDeclaration>()

            parsed.filePath shouldBe file.absolutePath
            parsed.filePath shouldNotBe file.canonicalPath
            parsed.packageName shouldBe "com.example"
            parsed.classes.map { it.name } shouldBe listOf("PublicThing")
            parsed.classes.single().sourceLine shouldBe 3
        }
    }

    "(2) MapSymbolLookup を渡すと、別ファイルの同じパッケージのクラスが FQ 名に解決される" {
        fixtureProject(
            "src/UsesSibling.kt" to USES_SIBLING_KT,
            "src/PublicThing.kt" to PUBLIC_THING_KT,
        ) { root ->
            val files = listOf(File(root, "src/UsesSibling.kt"), File(root, "src/PublicThing.kt"))
            val lookup = MapSymbolLookup(PsiParser.getDeclaredClassFqNames(files), PsiParser.getDeclaredTypeAliases(files))

            val parsed = PsiParser.parseFile(files.first(), lookup).shouldBeInstanceOf<FileDeclaration>()

            // `PublicThing` is written bare in `UsesSibling`; only the lookup knows it is `com.example.PublicThing`.
            parsed.usages.map { it.targetFqName } shouldContain "com.example.PublicThing"
        }
    }

    "(3) public constructor で組んだ graph を FilesRuleBuilder(graph).check(graph) が読む" {
        fixtureProject(
            "src/PublicThing.kt" to PUBLIC_THING_KT,
            "src/Helper.kt" to HELPER_KT,
        ) { root ->
            val graph = graphOf(root, "src/PublicThing.kt", "src/Helper.kt")

            val report = audit { FilesRuleBuilder(graph).apply { allowEmpty(); should() nameEndsWith "Thing.kt" }.check(graph) }

            // The explicit `main / PRODUCTION` membership is what `SourceSets.production()` selects.
            report.violations.map { it.subject.name } shouldBe listOf("Helper.kt")
        }
    }

    "(4) failOnSeverity = null なら check() は投げず、全件が violations に入る。ClassSubject の line は 1 始まり" - {
        "audit では全件が report に入り、line は宣言行" {
            fixtureProject(
                "src/PublicThing.kt" to PUBLIC_THING_KT,
                "src/InternalThing.kt" to INTERNAL_THING_KT,
            ) { root ->
                val graph = graphOf(root, "src/PublicThing.kt", "src/InternalThing.kt")

                val report = audit { ClassesRuleBuilder(graph).apply { allowEmpty(); should().bePrivate() }.check(graph) }

                report.violations.size shouldBe 2
                val publicThing = report.violations.single { it.subject.name == "com.example.PublicThing" }
                val subject = publicThing.subject.shouldBeInstanceOf<Subject.ClassSubject>()
                subject.simpleName shouldBe "PublicThing"
                subject.location?.line shouldBe 3
                File(subject.location?.filePath.orEmpty()).isAbsolute shouldBe true
                publicThing.sourceLocation shouldBe subject.location
                publicThing.isSuppressed shouldBe false
            }
        }

        "同じ規則を failOnSeverity = ERROR で走らせると AssertionError" {
            fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
                val graph = graphOf(root, "src/PublicThing.kt")
                withFailOnSeverity(Severity.ERROR) {
                    silently {
                        shouldThrow<AssertionError> {
                            ClassesRuleBuilder(graph).apply { allowEmpty(); should().bePrivate() }.check(graph)
                        }
                    }
                }
            }
        }
    }

    "(5) that() 0 件は allowEmpty() 無しで AssertionError、有りで空の report。should() 無しは AssertionError" {
        fixtureProject("src/PublicThing.kt" to PUBLIC_THING_KT) { root ->
            val graph = graphOf(root, "src/PublicThing.kt")

            val emptySelection = audit {
                shouldThrow<AssertionError> {
                    ClassesRuleBuilder(graph).apply { that() inPackage "com.nowhere.."; should().bePublic() }.check(graph)
                }
            }
            emptySelection.message.orEmpty() shouldContain "allowEmpty()"

            val allowed = audit {
                ClassesRuleBuilder(graph).apply { allowEmpty(); that() inPackage "com.nowhere.."; should().bePublic() }.check(graph)
            }
            allowed.violations.shouldBeEmpty()

            val noAssertion = audit {
                shouldThrow<AssertionError> { FilesRuleBuilder(graph).apply { allowEmpty() }.check(graph) }
            }
            noAssertion.message.orEmpty() shouldContain "should()"
        }
    }

    "(6) files の Violation は CustomSubject(name = ファイル名) で line = 1、sourceLocation == subject.location" {
        fixtureProject("src/Helper.kt" to HELPER_KT) { root ->
            val graph = graphOf(root, "src/Helper.kt")

            val report = audit { FilesRuleBuilder(graph).apply { allowEmpty(); should() nameEndsWith "Thing.kt" }.check(graph) }

            val violation = report.violations.single()
            val subject = violation.subject.shouldBeInstanceOf<Subject.CustomSubject>()
            subject.name shouldBe "Helper.kt"
            subject.location?.line shouldBe 1
            violation.sourceLocation shouldBe subject.location
            violation.ruleId shouldBe "files.rule"
        }
    }
})
