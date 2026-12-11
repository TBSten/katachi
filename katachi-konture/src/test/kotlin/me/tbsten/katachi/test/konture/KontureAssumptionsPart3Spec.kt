@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package me.tbsten.katachi.test.konture

import io.github.baole.konture.ClassesRuleBuilder
import io.github.baole.konture.FilesRuleBuilder
import io.github.baole.konture.FunctionsRuleBuilder
import io.github.baole.konture.Konture
import io.github.baole.konture.LayeredArchitectureBuilder
import io.github.baole.konture.ModulesRuleBuilder
import io.github.baole.konture.ProjectGraph
import io.github.baole.konture.PropertiesRuleBuilder
import io.github.baole.konture.RuleDefinition
import io.github.baole.konture.RuleSet
import io.github.baole.konture.SlicesRuleBuilder
import io.github.baole.konture.impl.PsiParser
import io.github.baole.konture.scope
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import java.lang.reflect.Modifier
import me.tbsten.katachi.konture.KontureConstraintScope
import me.tbsten.katachi.konture.KontureDefaultGraphShadows

/** Continues [KontureAssumptionsSpec]. */
class KontureAssumptionsPart3Spec : FreeSpec({
    "(11) 既定の graph への入口は、KontureDefaultGraphShadows の @Deprecated(ERROR) メンバ（継承したものを含む）と名前と引数の型で 1 対 1" {
        // Konture's entry points to the default graph, read out of every file facade class
        // (`*Kt`) of the `io.github.baole.konture` package in Konture's jar: the `Konture.*`
        // extensions that return a rule builder, a `RuleSet` or `Unit` (`assertNoCycles`, the
        // block forms that run and assert at once, `layered`, `Konture.architecture`,
        // `Konture.architectureRules`), and the receiver-less functions that take a DSL block and
        // return `Unit`, a `RuleDefinition` or a `RuleSet` (`architecture`, `rule`,
        // `architectureRules`). The `scope` family is deliberately not shadowed -- it fails loudly
        // at run time anyway (8) -- so it is excluded here by return type. A receiver shows up in
        // bytecode as the first parameter: `KontureFileScope.assertTrue(...)` and
        // `List<FileDeclarationContext>.assertFilesTrue(...)` take their receiver first and are not
        // entry points, while the receiver-less ones take a rule id or name (`String`), a
        // `ProjectGraph` or the block itself first.
        val entryReturnTypes = setOf(
            FilesRuleBuilder::class.java,
            ClassesRuleBuilder::class.java,
            FunctionsRuleBuilder::class.java,
            PropertiesRuleBuilder::class.java,
            ModulesRuleBuilder::class.java,
            SlicesRuleBuilder::class.java,
            LayeredArchitectureBuilder::class.java,
            RuleSet::class.java,
            RuleDefinition::class.java,
            Void.TYPE,
        )
        val receiverlessReturnTypes = setOf(RuleSet::class.java, RuleDefinition::class.java, Void.TYPE)
        val facades = kontureFacadeClasses()
        withClue("Konture の jar から facade が読めている") {
            facades.map { it.simpleName } shouldContain "ExtensionsKt"
        }
        val konture = facades.flatMap { facade ->
            facade.declaredMethods
                .filter { Modifier.isPublic(it.modifiers) && !it.isSynthetic && !it.name.contains('$') }
                .filter { method ->
                    val first = method.parameterTypes.firstOrNull()
                    val onKonture = first == Konture::class.java
                    val onNothing = first == Function1::class.java ||
                        first == String::class.java ||
                        first == ProjectGraph::class.java
                    val takesBlock = method.parameterTypes.any { it == Function1::class.java }
                    (onKonture && method.returnType in entryReturnTypes) ||
                        (onNothing && takesBlock && method.returnType in receiverlessReturnTypes)
                }
        }.map { it.signature() }.toSet()

        // A member extension of an interface takes its extension receiver as the first JVM
        // parameter, which is exactly what the top level extension does too -- so `(name,
        // parameter types)` is directly comparable between the two. `Nothing` compiles to
        // `java.lang.Void`, which is what tells a shadow from a real member.
        // The module graph rules are declared in KontureModuleGraphShadows and inherited, so the inherited members count too.
        val shadowed = KontureDefaultGraphShadows::class.java.methods
            // The compiler's `access$...$jd` bridges for default bodies are not declarations.
            .filterNot { it.isSynthetic || it.name.contains('$') }
            .filter { it.returnType == Void::class.java }
            .map { it.signature() }
            .toSet()

        withClue("KontureDefaultGraphShadows が shadow していない Konture の入口") {
            konture.filterNot { it in shadowed }.shouldBeEmpty()
        }
        withClue("Konture に無い綴りを shadow している") {
            shadowed.filterNot { it in konture }.shouldBeEmpty()
        }
        konture.size shouldBe 37
        // And the scope a block runs against inherits every one of them, so they win resolution there.
        KontureConstraintScope::class.java.interfaces.toList() shouldContain KontureDefaultGraphShadows::class.java
    }

    "(12) getDeclaredClassFqNames は .kt だけを読む" {
        fixtureProject(
            "src/PublicThing.kt" to PUBLIC_THING_KT,
            "src/Task.kts" to "class FromScript\n",
        ) { root ->
            val names = PsiParser.getDeclaredClassFqNames(listOf(File(root, "src/PublicThing.kt"), File(root, "src/Task.kts")))

            names shouldContainExactly setOf("com.example.PublicThing")
        }
    }

    "(13) @Suppress(\"konture:classes.rule\") を付けたクラスの Violation は isSuppressed = true" {
        fixtureProject("src/Suppressed.kt" to SUPPRESSED_CLASS_KT) { root ->
            val graph = graphOf(root, "src/Suppressed.kt")

            val report = audit { ClassesRuleBuilder(graph).apply { allowEmpty(); should().bePrivate() }.check(graph) }

            val violation = report.violations.single()
            violation.subject.name shouldBe "com.example.Suppressed"
            violation.isSuppressed shouldBe true
        }
    }

    "(14) KDoc に書いた語彙がそのままコンパイルできる" {
        // Nothing runs these. That they compile is the assertion: a renamed or deprecated
        // Konture spelling in a documented example would be an unresolved reference, or under
        // `-Werror` a deprecation, rather than a wrong answer.
        val fromScopeKDoc: KontureConstraintScope.() -> Unit = {
            classes { should() notDependOnPackages "androidx.compose.." }
            files { should() nameEndsWith "UseCase.kt" }
            classes { that() nameEndsWith "UseCase"; should().bePublic() }
            functions { that() haveName "invoke"; should().bePublic() }
            properties { should().beVal() }
            classes { should().beInternal() }
        }
        val fromKontureKDoc: KontureConstraintScope.() -> Unit = {
            classes { should() notDependOnPackages "com.google.devtools.ksp.." }
        }

        listOf(fromScopeKDoc, fromKontureKDoc).size shouldBe 2
    }
})
