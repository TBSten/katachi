@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.markdown.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraint
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.filecontent.internal.ContentFormat
import me.tbsten.katachi.filecontent.internal.declareContentFileConstraint
import me.tbsten.katachi.filecontent.internal.failuresOfViolations
import me.tbsten.katachi.filecontent.internal.filesOfFormat
import me.tbsten.katachi.markdown.MarkdownFileContentScope

// `mdFileContent { }` is the same block under a shorter name, so both are reported under this one.
private const val MARKDOWN_FILE_CONTENT_NAME: String = "markdownFileContent"

// Both spellings read both extensions: `markdown` is the name of the format here, not of an extension.
private val MARKDOWN_FORMAT = ContentFormat(name = "Markdown", extensions = listOf(".md", ".markdown"))

internal fun declareMarkdownContent(scope: FileConstraintScope, name: String?, block: MarkdownFileContentScope.() -> Unit, declaredAt: DeclarationSite) {
    val shape = buildMarkdownShape(block, declaredAt)
    val constraint = FileConstraint { subject ->
        filesOfFormat(subject, MARKDOWN_FORMAT).flatMap { file -> failuresOfViolations(file, checkMarkdown(parseMarkdown(subject.textOf(file)), shape)) }
    }
    declareContentFileConstraint(scope, MARKDOWN_FILE_CONTENT_NAME, name, declaredAt, constraint)
}
