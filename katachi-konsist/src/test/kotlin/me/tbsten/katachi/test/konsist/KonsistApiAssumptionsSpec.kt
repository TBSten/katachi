package me.tbsten.katachi.test.konsist

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.ext.list.withNameEndingWith
import com.lemonappdev.konsist.api.provider.KoBaseProvider
import com.lemonappdev.konsist.api.provider.KoLocationProvider
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import me.tbsten.katachi.konsist.KonsistScope
import me.tbsten.katachi.test.fixture.fixturePath
import me.tbsten.katachi.test.fixture.fixtureProject

/** Continues [KonsistAssumptionsSpec]: the API katachi reads and shadows — locations, the 12 extensions of `api.verify`, and the KDoc vocabulary. */
class KonsistApiAssumptionsSpec : FreeSpec({
    "(6) KoLocationProvider.location が読める" - {
        "location は path:line:column の形で返る" {
            fixtureProject("src/main/kotlin/com/example/Service.kt" to SERVICE_KT) { root ->
                val scope = Konsist.scopeFromExternalDirectories(listOf(root.fixturePath("src")))
                val klass = scope.classes().single()

                val path = root.fixturePath("src/main/kotlin/com/example/Service.kt")
                klass.location shouldBe "$path:3:1"
            }
        }

        "スコープ内のどの宣言を読んでも投げない" {
            fixtureProject(
                "src/main/kotlin/com/example/Service.kt" to SERVICE_KT,
                "src/main/kotlin/com/example/Repository.kt" to REPOSITORY_KT,
            ) { root ->
                val scope = Konsist.scopeFromExternalDirectories(listOf(root.fixturePath("src")))

                // `location` is computed from PSI offsets and is documented as able to throw
                // when there is none, so the evaluator wraps every read. Reading every
                // declaration of a parsed scope is the case katachi actually hits, and none of
                // them throws -- but a file declaration is not a `KoLocationProvider` at all
                // (it carries `KoNameProvider` and `KoPathProvider` only). A rejection reported
                // against a whole file therefore has `line = null` by construction, which is
                // why the evaluator narrows with `as?` instead of assuming the interface.
                val byType = scope.declarations().associate { declaration ->
                    val locatable = declaration as? KoLocationProvider
                    val location = locatable?.let { runCatching { it.location }.getOrNull() }
                    declaration::class.simpleName.orEmpty() to when {
                        locatable == null -> "not locatable"
                        location == null -> "threw"
                        else -> "readable"
                    }
                }

                byType shouldBe mapOf(
                    "KoFileDeclarationCore" to "not locatable",
                    "KoPackageDeclarationCore" to "readable",
                    "KoClassDeclarationCore" to "readable",
                    "KoFunctionDeclarationCore" to "readable",
                )
            }
        }
    }

    "(7) api.verify の public 拡張はちょうど 12 本" {
        // The shadow written in the next step has to cover every one of these, so the count is
        // pinned here rather than counted by hand at review time. `$default` bridges are the
        // compiler's, not part of the surface.
        val verify = Class.forName(VERIFY_CLASS_NAME)
        val declared = verify.declaredMethods
            .filter { Modifier.isPublic(it.modifiers) }
            .filterNot { it.name.endsWith("\$default") }

        declared.size shouldBe 12

        declared.map { "${it.name}(${it.parameterTypes.first().simpleName})" }.sorted() shouldBe
            listOf(
                "assertEmpty(List)",
                "assertEmpty(Sequence)",
                "assertFalse(KoBaseProvider)",
                "assertFalse(List)",
                "assertFalse(Sequence)",
                "assertNotEmpty(List)",
                "assertNotEmpty(Sequence)",
                "assertNotNull(KoBaseProvider)",
                "assertNull(KoBaseProvider)",
                "assertTrue(KoBaseProvider)",
                "assertTrue(List)",
                "assertTrue(Sequence)",
            )
    }

    "(7b) その 12 本すべてが KonsistScope のメンバ（KonsistAssertionShadows から継承）として shadow されている" {
        // The containment is only as good as its coverage: one spelling left unshadowed is a
        // way back to `assertTrue`, and nothing about the call site would look different. So
        // the two surfaces are compared as sets rather than counted.
        //
        // A member extension of an interface takes its extension receiver as the first JVM
        // parameter, which is exactly what the top level extension does too, so the signatures are
        // directly comparable. Every parameter is compared: a call that names a parameter the shadow
        // lacks (`rule = KoRule(...)`, new in Konsist 1.0) resolves to Konsist's own assertion.
        val konsist = Class.forName(VERIFY_CLASS_NAME).declaredMethods
            .filter { Modifier.isPublic(it.modifiers) }
            .filterNot { it.name.endsWith("\$default") }
            .map(::signatureOf)
            .toSet()

        // The shadows are declared in KonsistAssertionShadows and inherited, which keeps them members of the scope.
        val shadowed = KonsistScope::class.java.methods
            .filterNot { it.name.endsWith("\$default") }
            .map(::signatureOf)
            .toSet()

        withClue("KonsistScope が shadow していない api.verify の綴り") {
            konsist.filterNot { it in shadowed }.shouldBeEmpty()
        }
        // Reads as an assertion about the size of the hole rather than about the size of the
        // shadow: a spelling katachi adds of its own (`must`) is fine, a Konsist one is not.
        konsist.size shouldBe 12
    }

    "(8) KDoc に書いた語彙がそのままコンパイルできる" {
        // Nothing runs these -- `KonsistScope` has no implementation until the next step. That
        // they compile is the assertion: `hasInternalModifier` and `hasPublicOrDefaultModifier`
        // are properties (javap: `getHasInternalModifier()`), so a `()` anywhere in
        // the documented examples would be an unresolved reference rather than a wrong answer.
        val fromKonsistScopeKDoc: KonsistScope.() -> Unit = {
            classes().must { it.hasInternalModifier }
            declarations().mustNot { it.toString().contains("TODO") }
        }

        val fromMustKDoc: KonsistScope.() -> Unit = {
            classes().withNameEndingWith("UseCase")
                .must { klass -> klass.hasFunction { it.name == "invoke" } }
            functions().must { it.hasPublicOrDefaultModifier }
        }

        val fromMustNotAndEmptyKDoc: KonsistScope.() -> Unit = {
            files.mustNot { file -> file.imports.any { it.name.startsWith("android.") } }
            classes().filter { it.hasPublicOrDefaultModifier }.mustBeEmpty()
        }

        // `declarations()` returns `List<KoBaseDeclaration>`, whose only supertype is
        // `KoBaseProvider`. This is why `must` is bounded there and not at `KoPathProvider`:
        // with the tighter bound, the most natural Konsist query of all would not compile and
        // a user would be pushed straight back to `assertTrue`.
        val bound: List<KoBaseProvider> = emptyList()
        bound.isEmpty() shouldBe true

        listOf(fromKonsistScopeKDoc, fromMustKDoc, fromMustNotAndEmptyKDoc).size shouldBe 3
    }
})

private fun signatureOf(method: Method): String =
    "${method.name}(${method.genericParameterTypes.joinToString { it.typeName }})"
