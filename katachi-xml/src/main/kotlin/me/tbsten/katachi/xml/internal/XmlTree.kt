@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.xml.internal

import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.filecontent.internal.ContentLocation

// The part of an XML file the check looks at: element names and attributes as written (a prefix is
// part of the name, `android:name`), the text an element holds, and where each of them starts.

internal data class XmlAttribute(val name: String, val value: String, val location: ContentLocation)

/** [text] is all the text directly inside the element, trimmed; it is empty when there is none. */
internal data class XmlElement(
    val name: String,
    val location: ContentLocation,
    val attributes: List<XmlAttribute>,
    val children: List<XmlElement>,
    val text: String,
    val textLocation: ContentLocation,
)

internal sealed interface XmlParseResult {
    data class Parsed(val root: XmlElement) : XmlParseResult

    data class Invalid(val message: String, val location: ContentLocation) : XmlParseResult
}
