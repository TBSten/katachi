@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.xml

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.dsl.xml.xmlFile
import me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException
import me.tbsten.katachi.test.fixture.fixtureProject
import me.tbsten.katachi.xml.XmlFileContentScope
import me.tbsten.katachi.xml.xmlFileContent

/**
 * `xmlFileContent { }` end to end, on a real fixture project.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.xml.test` にしてはいけない。
 * captureDeclarationSite() が自分のフレームを読み飛ばし、宣言位置が kotest 内部を指す。
 */
class XmlFileContentSpec : FreeSpec({
    fun run(xml: String, declare: context(FileConstraintScope) () -> Unit): List<String> =
        fixtureProject("src/AndroidManifest.xml" to xml) { root ->
            val definition = architecture {
                files = wholeTree()
                "Manifest".role {
                    layout {
                        // The fixture's own project root marker, which the whole tree walk sees.
                        "gradlew".file()
                        "src" {
                            "AndroidManifest".xmlFile()
                            declare()
                        }
                    }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck())
                .filterIsInstance<UnsatisfiedFileConstraint>()
                .map { "${it.declaration} @${it.line} ${it.reasons.joinToString { reason -> reason.text }}" }
        }

    fun content(xml: String, block: XmlFileContentScope.() -> Unit): List<String> = run(xml) { xmlFileContent(block) }

    val manifest = """
        <manifest xmlns:android="x">
          <uses-permission android:name="INTERNET"/>
          <application android:label="app"/>
        </manifest>
    """.trimIndent()

    "許した要素・属性だけを持つ XML は違反にならない" {
        content(manifest) {
            required("manifest") {
                allowAttribute("xmlns:android")
                allowElement("uses-permission") { requiredAttribute("android:name") }
                requiredElement("application") { allowAttribute("android:label") }
            }
        }.shouldBeEmpty()
    }

    "どの行も許さない要素は違反になり、XML の行がつく (deny by default)" {
        val violations = content(manifest) {
            required("manifest") {
                allowAttribute("xmlns:android")
                requiredElement("application") { allowAttribute("android:label") }
            }
        }
        violations shouldHaveSize 1
        violations.single() shouldContain "uses-permission"
        violations.single() shouldContain "@2"
    }

    "要らない属性・足りない必須属性・足りない必須要素が違反になる" {
        content(manifest) {
            required("manifest") {
                allowElement("uses-permission") { requiredAttribute("android:maxSdkVersion") }
                requiredElement("application") { anythingInside() }
                requiredElement("queries")
            }
        }.size shouldBe 4
    }

    "anythingInside は中身を検査しない" {
        content(manifest) { required("manifest") { anythingInside() } }.shouldBeEmpty()
    }

    "属性値と text はパターンで検査する" {
        content("""<a kind="x">hello</a>""") {
            required("a") {
                allowAttribute("kind", "{x,y}")
                text("h*")
            }
        }.shouldBeEmpty()
        content("""<a kind="z">hello</a>""") {
            required("a") {
                allowAttribute("kind", "{x,y}")
                text("h*")
            }
        } shouldHaveSize 1
    }

    "count を超えた・足りない子要素は、ktFileContent と同じ文面で違反になる" {
        content("<a><b/><b/></a>") { required("a") { allowElement("b", count = 1..1) } }.single() shouldContain
            "<b> elements, 2 found, at most 1 allowed"
        content("<a/>") { required("a") { allowElement("b", count = 2..3) } }.single() shouldContain
            "<b> elements, 0 found, at least 2 expected"
        content("<a/>") { required("a") { requiredElement("b") } }.single() shouldContain "the element <b>"
    }

    "壊れた XML は構文エラーの違反になる" {
        content("<a><b></a>") { required("a") } shouldHaveSize 1
    }

    "Role の .xml 以外のファイルは読まない" {
        fixtureProject("AndroidManifest.xml" to "<manifest/>", "README.md" to "# app") { root ->
            val definition = architecture {
                files = wholeTree()
                "Manifest".role {
                    // `gradlew` and the README are files of the role too, and neither is XML.
                    layout { "gradlew".file(); "README.md".file(); "AndroidManifest".xmlFile() }
                    xmlFileContent { required("manifest") }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck()).shouldBeEmpty()
        }
    }

    "ファイルがあるのに .xml が 1 つも無いと、検査できなかったと報告する" {
        fixtureProject("icon.svg" to "<svg/>") { root ->
            val definition = architecture {
                files = wholeTree()
                "Icon".role {
                    layout { "gradlew".file(); "icon.svg".file() }
                    xmlFileContent { required("svg") }
                }
            }
            val cause = definition.validate(RealFileSystem(root), FileConstraintCheck())
                .single().shouldBeInstanceOf<UncheckedFileConstraint>().cause
                .shouldBeInstanceOf<KatachiContentNoMatchingFilesException>()
            cause.role shouldBe "Icon"
            cause.constraintName shouldBe "xmlFileContent"
            cause.extensions shouldBe listOf(".xml")
            cause.given shouldBe 2
            cause.message shouldContain "none of them a .xml file"
        }
    }

    "まだファイルが無い場所の block は何も報告しない" {
        fixtureProject { root ->
            val definition = architecture {
                files = wholeTree()
                "Root".role { layout { "gradlew".file() } }
                "Layout".role {
                    layout { "res" / "layout" / "*".xmlFile() }
                    xmlFileContent { required("LinearLayout") }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck()).shouldBeEmpty()
        }
    }
})
