@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.xml

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentFormat
import me.tbsten.katachi.filecontent.internal.declareContentFileConstraint
import me.tbsten.katachi.filecontent.internal.filesOfFormat
import me.tbsten.katachi.filecontent.internal.syntaxErrorLabel
import me.tbsten.katachi.filecontent.internal.failuresOfViolations
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.FileConstraintFailure
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.xml.internal.XmlFileShape
import me.tbsten.katachi.xml.internal.XmlParseResult
import me.tbsten.katachi.xml.internal.buildXmlShape
import me.tbsten.katachi.xml.internal.checkXml
import me.tbsten.katachi.xml.internal.parseXml

private const val XML_FILE_CONTENT_NAME: String = "xmlFileContent"

private val XML_FORMAT = ContentFormat(name = "XML", extensions = listOf(".xml"))

/**
 * Declares what the role's XML files may hold, written the way the file itself is written.
 *
 * ## What the block says
 * - **Nothing is allowed that no line allows (deny by default).** An empty `xmlFileContent { }`
 *   rejects every file's root element.
 * - **The block names the root element**: `allow("manifest")` lets it be the root and
 *   `required("manifest")` asks for it ([XmlFileContentScope]).
 * - **The block of an element says what is inside it**: its attributes, its child elements and its
 *   text ([XmlElementScope]). `anythingInside()` leaves the inside unchecked.
 * - **A name is a pattern**, the glob of a layout key and of a `ktFileContent { }` name: `*` (any
 *   characters), `?` (one character), `[abc]` (one of a list) and `{a,b}` (one of them).
 *
 * ## How XML is read
 * - A name is read as the file writes it: `android:name` is the name `android:name`, and a
 *   namespace prefix is not resolved.
 * - The entities `&lt; &gt; &amp; &quot; &apos;` and character references are decoded, and a
 *   `CDATA` section is text. Comments, processing instructions and the XML declaration are skipped.
 * - A file with a `DOCTYPE` is not valid for this check, so nothing outside the file is ever read.
 * - A file that is not valid XML is a violation by itself (`Invalid XML`, with the line the parser
 *   gave up at), since nothing else can be checked.
 *
 * ## Which files it reads
 * The files it covers whose name ends in `.xml`; any other file is skipped, as
 * `ktFileContent { }` skips what is not `.kt`. Written on the role it covers every file of the
 * role, and written inside a directory of the layout only the files under that directory. A block
 * that covers files and reads none of them is reported instead of passing
 * ([me.tbsten.katachi.filecontent.KatachiContentNoMatchingFilesException]).
 *
 * ## One unnamed block per role
 * A role holds one unnamed `xmlFileContent { }`. To write several, name each:
 * `"the permissions".xmlFileContent { }`. It is checked by `FileConstraintCheck()`.
 *
 * ## Example 1: the shape of an Android manifest
 * ```kt
 * "Manifest".role {
 *     layout { "AndroidManifest".xmlFile() }
 *     xmlFileContent {
 *         required("manifest") {
 *             allowAttribute("xmlns:android")
 *             allowElement("uses-permission") { requiredAttribute("android:name") }
 *             requiredElement("application") { anythingInside() }
 *         }
 *     }
 * }
 * ```
 *
 * ## Example 2: what a file that breaks it is reported as
 * ```kt
 * // AndroidManifest.xml
 * // 1: <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example">
 * // 2:   <uses-permission/>
 * // 3:   <queries/>
 * // 4: </manifest>
 * //
 * // AndroidManifest.xml:1 /manifest/@package: Not allowed: the attribute package
 * // AndroidManifest.xml:2 /manifest/uses-permission: Missing: the attribute android:name
 * // AndroidManifest.xml:3 /manifest/queries: Not allowed: the element <queries>
 * // AndroidManifest.xml:1 /manifest: Missing: the element <application>
 * ```
 *
 * ## Example 3: one of several roots, for the layouts of one directory
 * ```kt
 * "Layout".role {
 *     layout {
 *         "res/layout" {
 *             "*".xmlFile()
 *             xmlFileContent {
 *                 allow("{LinearLayout,FrameLayout}") { anythingInside() }
 *                 allow("androidx.constraintlayout.widget.ConstraintLayout") { anythingInside() }
 *             }
 *         }
 *     }
 * }
 * ```
 *
 * @param block the lines, written in [XmlFileContentScope].
 * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when a name or a value pattern is not one katachi reads.
 * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when a line is written in a way that means
 *   nothing: a `count` no number of elements is in, or a second `text()` in one block.
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintWithoutLayoutException when the role it is
 *   written on declares no `layout { }`, so nothing could ever be covered.
 * @featured
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun xmlFileContent(block: XmlFileContentScope.() -> Unit) {
    declare(fileConstraintScope, null, block, DeclarationSite.capture())
}

/**
 * [xmlFileContent] with a name for the block, printed in the report next to the role.
 *
 * ## The name
 * `this` is a sentence about the shape ("the shape of the manifest"), not an identifier. The
 * report prints it as `<name> (xmlFileContent)`. Everything else is as for the unnamed form.
 *
 * ## Several blocks on one role
 * A role holds one unnamed block and any number of named ones, each reported under its own name,
 * so a file that breaks one rule is told which.
 *
 * ## Example 1: name the shape of a manifest
 * ```kt
 * "Manifest".role {
 *     layout { "AndroidManifest".xmlFile() }
 *     "the shape of the manifest".xmlFileContent {
 *         required("manifest")
 *     }
 * }
 * ```
 *
 * ## Example 2: two rules, each reported under its own name
 * ```kt
 * "Manifest".role {
 *     layout { "AndroidManifest".xmlFile() }
 *     "a manifest declares exactly one application".xmlFileContent {
 *         required("manifest") {
 *             requiredElement("application", count = 1..1)
 *             allowAttribute("*")
 *             allowElement("*")
 *         }
 *     }
 *     "the package is ours".xmlFileContent {
 *         required("manifest") {
 *             requiredAttribute("package", "com.example.*")
 *             allowAttribute("xmlns:*")   // not "*": a line that matches `package` too would let any value be
 *             allowElement("*")
 *         }
 *     }
 * }
 * ```
 *
 * @param block the lines, written in [XmlFileContentScope].
 * @throws me.tbsten.katachi.dsl.KatachiFileConstraintNameException when the name is blank or holds a line break.
 * @throws me.tbsten.katachi.filecontent.KatachiContentPatternException when a name or a value pattern is not one katachi reads.
 * @throws me.tbsten.katachi.filecontent.KatachiContentLineException when a line is written in a way that means
 *   nothing: a `count` no number of elements is in, or a second `text()` in one block.
 */
@ExperimentalKatachiApi
context(fileConstraintScope: FileConstraintScope)
public fun String.xmlFileContent(block: XmlFileContentScope.() -> Unit) {
    declare(fileConstraintScope, this, block, DeclarationSite.capture())
}

private fun declare(scope: FileConstraintScope, name: String?, block: XmlFileContentScope.() -> Unit, declaredAt: DeclarationSite) {
    val shape = buildXmlShape(block, declaredAt)
    val constraint = FileConstraint { subject -> filesOfFormat(subject, XML_FORMAT).flatMap { file -> failuresOf(file, subject.textOf(file), shape) } }
    declareContentFileConstraint(scope, XML_FILE_CONTENT_NAME, name, declaredAt, constraint)
}

private fun failuresOf(file: String, text: String, shape: XmlFileShape): List<FileConstraintFailure> = when (val parsed = parseXml(text)) {
    is XmlParseResult.Parsed -> failuresOfViolations(file, checkXml(parsed.root, shape))
    is XmlParseResult.Invalid -> listOf(
        FileConstraintFailure(
            file = file,
            line = parsed.location.line,
            reasons = listOf(syntaxErrorLabel("XML", parsed.location.line) to parsed.message),
            howToFix = listOf("Fix the syntax of the file; nothing else can be checked until it parses"),
        ),
    )
}
