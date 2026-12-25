@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.json.internal

import io.github.optimumcode.json.schema.JsonSchema
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.dsl.DeclarationSite
import me.tbsten.katachi.dsl.FileConstraintSubject
import me.tbsten.katachi.json.KatachiJsonSchemaException

/**
 * Where a constraint gets its JSON Schema from.
 *
 * A [Given] schema is read once, when the constraint is declared. A [Located] one is read every
 * time the check runs, so a schema that changes at its URL is the one the next check uses; within
 * one run it is read once, however many files and constraints name it.
 *
 * ## Example 1: a schema read from a project relative path
 * ```kt
 * val source: JsonSchemaSource = JsonSchemaSource.Located("schemas/config.json", DeclarationSite.capture())
 * ```
 */
@InternalKatachiApi
public sealed interface JsonSchemaSource {
    /** The compiled schema, read now or taken from the run's cache. */
    public fun load(subject: FileConstraintSubject): JsonSchema

    /**
     * A schema compiled while the constraint was declared.
     *
     * ## Example 1: a schema written in the definition
     * ```kt
     * JsonSchemaSource.Given(compileSchema(element, "the given schema", DeclarationSite.capture()))
     * ```
     */
    public class Given(private val schema: JsonSchema) : JsonSchemaSource {
        override fun load(subject: FileConstraintSubject): JsonSchema = schema
    }

    /**
     * A schema that a URL or a project relative path names, read when the check runs.
     *
     * ## Example 1: a schema published at a URL
     * ```kt
     * JsonSchemaSource.Located("https://example.com/schema.json", DeclarationSite.capture())
     * ```
     */
    public class Located(private val location: String, private val declaredAt: DeclarationSite) : JsonSchemaSource {
        override fun load(subject: FileConstraintSubject): JsonSchema =
            subject.memo(LocatedKey(location, subject.projectRoot), JsonSchema::class) { read(subject.projectRoot) }

        private fun read(projectRoot: String): JsonSchema {
            val text = if (isUrl(location)) fetch() else readFile(projectRoot)
            val element = try {
                Json.parseToJsonElement(text)
            } catch (cause: IllegalArgumentException) {
                throw KatachiJsonSchemaException(location, "It is not JSON: ${cause.message}", declaredAt, cause)
            }
            return compileSchema(element, location, declaredAt)
        }

        private fun readFile(projectRoot: String): String {
            val file = File(projectRoot, location)
            return try {
                file.readText()
            } catch (cause: IOException) {
                throw KatachiJsonSchemaException(location, "The file ${file.path} cannot be read: ${cause.message}", declaredAt, cause)
            }
        }

        private fun fetch(): String {
            val response = try {
                val request = HttpRequest.newBuilder(URI.create(location)).timeout(FETCH_TIMEOUT).GET().build()
                HTTP.send(request, HttpResponse.BodyHandlers.ofString())
            } catch (cause: IOException) {
                throw KatachiJsonSchemaException(location, "It cannot be fetched: ${cause.message}", declaredAt, cause)
            } catch (cause: InterruptedException) {
                Thread.currentThread().interrupt()
                throw KatachiJsonSchemaException(location, "Fetching it was interrupted", declaredAt, cause)
            }
            if (response.statusCode() !in 200..299) {
                throw KatachiJsonSchemaException(location, "The server answered HTTP ${response.statusCode()}", declaredAt)
            }
            return response.body()
        }
    }
}

private data class LocatedKey(val location: String, val projectRoot: String)

private val FETCH_TIMEOUT: Duration = Duration.ofSeconds(15)

private val HTTP: HttpClient by lazy {
    HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
}

/** `http://` and `https://` are fetched; anything else is a path under the project root. */
private fun isUrl(location: String): Boolean = location.startsWith("http://") || location.startsWith("https://")

/**
 * Turns [element] into a schema, naming [source] when it is not a valid one.
 *
 * ## Example 1: compile a schema value
 * ```kt
 * val schema = compileSchema(Json.parseToJsonElement("{ \"type\": \"object\" }"), "the given schema", DeclarationSite.capture())
 * ```
 */
@InternalKatachiApi
public fun compileSchema(element: JsonElement, source: String, declaredAt: DeclarationSite): JsonSchema = try {
    JsonSchema.fromJsonElement(element)
} catch (cause: IllegalArgumentException) {
    throw KatachiJsonSchemaException(source, "It is not a valid JSON Schema: ${cause.message}", declaredAt, cause)
} catch (cause: IllegalStateException) {
    throw KatachiJsonSchemaException(source, "It is not a valid JSON Schema: ${cause.message}", declaredAt, cause)
}
