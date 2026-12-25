@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.xml

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.dsl.xml.xmlFile
import me.tbsten.katachi.filecontent.KatachiContentLineException
import me.tbsten.katachi.filecontent.KatachiContentPatternException
import me.tbsten.katachi.test.fixture.fixtureProject
import me.tbsten.katachi.xml.XmlFileContentScope
import me.tbsten.katachi.xml.xmlFileContent

/** What `xmlFileContent { }` refuses where it is declared, and which line of it each violation names. */
class XmlDeclarationSpec : FreeSpec({
    fun declare(block: XmlFileContentScope.() -> Unit) =
        architecture { "Manifest".role { layout { "AndroidManifest".xmlFile() }; xmlFileContent(block) } }

    fun violations(xml: String, block: XmlFileContentScope.() -> Unit): List<UnsatisfiedFileConstraint> =
        fixtureProject("AndroidManifest.xml" to xml) { root ->
            val definition = architecture {
                files = wholeTree()
                "Manifest".role { layout { "gradlew".file(); "AndroidManifest".xmlFile() }; xmlFileContent(block) }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck()).filterIsInstance<UnsatisfiedFileConstraint>()
        }

    "名前のパターンは layout の key と同じ glob を読み、壊れていれば宣言の時点で断る" {
        violations("<project/>") { required("pro[ij]ect") } shouldBe emptyList()
        shouldThrow<KatachiContentPatternException> { declare { required("a{b") } }.pattern shouldBe "a{b"
    }

    "満たす数の無い count は宣言の時点で断る" {
        shouldThrow<KatachiContentLineException> { declare { required("a") { allowElement("b", count = 3..1) } } }
            .line shouldBe "allowElement(\"b\", count = 3..1)"
        shouldThrow<KatachiContentLineException> { declare { required("a") { requiredElement("b", count = -1..2) } } }
            .message shouldContain "No number satisfies it"
    }

    "text() を 2 回書くと宣言の時点で断る" {
        shouldThrow<KatachiContentLineException> { declare { required("a") { text("x*"); text("y*") } } }.line shouldBe "text()"
    }

    "違反の Declared at は、その違反を決めた行になる" {
        lateinit var root: DeclarationSite
        lateinit var attribute: DeclarationSite
        lateinit var counted: DeclarationSite
        val found = violations("""<a kind="z" extra="1"><b/><b/></a>""") {
            required("a") {
                allowAttribute("kind", "{x,y}").also { attribute = DeclarationSite.capture() }
                allowElement("b", count = 0..1).also { counted = DeclarationSite.capture() }
            }.also { root = DeclarationSite.capture() }
        }.associate { it.declaration to it.ruleDeclaredAt }
        // A value of the wrong form: the attribute line. Too many: the line with the count.
        found["/a/@kind"] shouldBe attribute
        found["/a"] shouldBe counted
        // An attribute nobody allowed: the line whose { } would have to allow it, which starts three lines above its end.
        found["/a/@extra"]?.lineNumber shouldBe root.lineNumber - 3
    }

    "許されていないものの直し方は、足す行をそのまま出す" {
        val fix = violations("""<a extra="1"/>""") { required("a") { } }.single().howToFix.last()
        fix.text shouldContain "Or allow it in the { } of the line at XmlDeclarationSpec.kt:"
        fix.code shouldBe listOf("allowAttribute(\"extra\")")
    }
})
