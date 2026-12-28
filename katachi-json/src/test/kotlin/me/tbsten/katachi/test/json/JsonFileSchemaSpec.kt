@file:OptIn(InternalKatachiApi::class)

package me.tbsten.katachi.test.json

import com.sun.net.httpserver.HttpServer
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.Json
import me.tbsten.katachi.InternalKatachiApi
import me.tbsten.katachi.check.FileConstraintCheck
import me.tbsten.katachi.check.UncheckedFileConstraint
import me.tbsten.katachi.check.UnsatisfiedFileConstraint
import me.tbsten.katachi.check.Violation
import me.tbsten.katachi.check.validate
import me.tbsten.katachi.dsl.FileConstraintScope
import me.tbsten.katachi.dsl.KatachiDuplicateFileConstraintNameException
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.dsl.json.jsonFile
import me.tbsten.katachi.dsl.wholeTree
import me.tbsten.katachi.json.KatachiJsonSchemaException
import me.tbsten.katachi.json.jsonFileSchema
import me.tbsten.katachi.test.fixture.fixtureProject

/**
 * `jsonFileSchema(...)` end to end, with the schema given as a value, as a project relative path
 * and as a URL served by a local server.
 *
 * NOTE: このファイルのパッケージを `me.tbsten.katachi.json.test` にしてはいけない。
 * captureDeclarationSite() が自分のフレームを読み飛ばし、宣言位置が kotest 内部を指す。
 */
class JsonFileSchemaSpec : FreeSpec({
    val schema = """{ "type": "object", "required": ["name"], "properties": { "name": { "type": "string" }, "port": { "type": "integer" } } }"""

    fun run(json: String, vararg extra: Pair<String, String>, declare: context(FileConstraintScope) () -> Unit): List<Violation> =
        fixtureProject("src/config.json" to json, *extra) { root ->
            val definition = architecture {
                files = wholeTree()
                "Config".role {
                    layout {
                        // The fixture's own project root marker, which the whole tree walk sees.
                        "gradlew".file()
                        "schema.json".file()
                        "src" {
                            "config".jsonFile()
                            declare()
                        }
                    }
                }
            }
            definition.validate(RealFileSystem(root), FileConstraintCheck())
        }

    fun List<Violation>.unsatisfied(): List<String> =
        filterIsInstance<UnsatisfiedFileConstraint>().map { "${it.declaration} @${it.line} ${it.reasons.joinToString { r -> r.text }}" }

    "値として渡したスキーマに合う JSON は違反にならない" {
        run("""{ "name": "app", "port": 80 }""", "schema.json" to schema) {
            jsonFileSchema(Json.parseToJsonElement(schema))
        }.unsatisfied().shouldBeEmpty()
    }

    "スキーマに反する値は、その値の行つきの違反になる" {
        val violations = run(
            """
                {
                  "name": "app",
                  "port": "eighty"
                }
            """.trimIndent(),
            "schema.json" to schema,
        ) {
            jsonFileSchema(Json.parseToJsonElement(schema))
        }.unsatisfied()
        violations shouldHaveSize 1
        violations.single() shouldContain "\$.port @3"
    }

    "required の欠けは、オブジェクトの行つきの違反になる" {
        val violations = run("""{ "port": 80 }""", "schema.json" to schema) {
            jsonFileSchema(Json.parseToJsonElement(schema))
        }.unsatisfied()
        violations shouldHaveSize 1
        violations.single() shouldContain "@1"
    }

    "プロジェクト相対パスのスキーマを読む" {
        val violations = run("""{ "port": 80 }""", "schema.json" to schema) {
            jsonFileSchema("schema.json")
        }.unsatisfied()
        violations shouldHaveSize 1
    }

    "壊れた JSON は構文エラーの違反になる" {
        val violations = run("{ \"name\": ", "schema.json" to schema) {
            jsonFileSchema(Json.parseToJsonElement(schema))
        }.unsatisfied()
        violations shouldHaveSize 1
        violations.single() shouldContain "Unexpected end of the file"
    }

    "URL のスキーマは検査のたびに取り直す" {
        val hits = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/schema.json") { exchange ->
            hits.incrementAndGet()
            val body = schema.toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/schema.json"
            repeat(2) {
                run("""{ "port": 80 }""", "schema.json" to schema) { jsonFileSchema(url) }.unsatisfied() shouldHaveSize 1
            }
            hits.get() shouldBe 2
        } finally {
            server.stop(0)
        }
    }

    "取れない URL は、全ファイル通すのではなく検査を止める" {
        val violations = run("""{ "name": "app" }""", "schema.json" to schema) {
            jsonFileSchema("http://127.0.0.1:1/none.json")
        }
        val unchecked = violations.filterIsInstance<UncheckedFileConstraint>().single()
        (unchecked.cause is KatachiJsonSchemaException) shouldBe true
        // A refused connection has no message of its own: the text must not end in "null", and must say what to do.
        unchecked.cause!!.message!! shouldNotContain "null"
        unchecked.cause!!.message!! shouldContain "keep a copy of the schema in the repository"
    }

    "pattern が読めないスキーマは、どの pattern がどこにあるかを添えて止まる" {
        val broken = """{ "type": "object", "properties": { "name": { "type": "string", "pattern": "[*?[" } } }"""
        val thrown = shouldThrow<KatachiJsonSchemaException> {
            run("""{}""", "schema.json" to schema) { jsonFileSchema(Json.parseToJsonElement(broken)) }
        }
        thrown.message!! shouldContain "The patterns it cannot read:"
        thrown.message!! shouldContain "/properties/name/pattern: [*?["
    }

    "oneOf のどの枝にも合わないとき、いちばん近い枝の違反だけを出す" {
        val oneOf = """{ "oneOf": [
            { "type": "object", "properties": { "a": { "type": "string" } }, "required": ["a"], "additionalProperties": false },
            { "type": "object", "properties": { "b": { "type": "integer" }, "c": { "type": "integer" } }, "required": ["b", "c"] }
        ] }"""
        val violations = run("""{ "b": 1, "c": "x" }""", "schema.json" to schema) {
            jsonFileSchema(Json.parseToJsonElement(oneOf))
        }.unsatisfied()
        // The first branch says "a is missing" and "b, c are not allowed": mistakes of a branch the file never meant.
        violations.joinToString("\n") shouldContain "$.c"
        violations.none { it.contains("$.b") } shouldBe true
        violations.none { it.contains("\"a\"") } shouldBe true
    }

    "壊れたスキーマを値で渡すと、定義の時点で止まる" {
        val thrown = runCatching {
            run("""{}""", "schema.json" to schema) { jsonFileSchema(Json.parseToJsonElement("""{ "type": 5 }""")) }
        }.exceptionOrNull()
        (thrown is KatachiJsonSchemaException) shouldBe true
    }

    "名前の無い jsonFileSchema を 1 つの Role に 2 つ書くと、fileConstraint { } ではなく jsonFileSchema(...) として断る" {
        val thrown = shouldThrow<KatachiDuplicateFileConstraintNameException> {
            architecture {
                "Config".role {
                    jsonFileSchema(Json.parseToJsonElement("""{ "type": "object" }"""))
                    jsonFileSchema(Json.parseToJsonElement("""{ "required": ["name"] }"""))
                    layout { "config".jsonFile() }
                }
            }
        }
        thrown.name shouldBe "jsonFileSchema"
        thrown.firstKind shouldBe "jsonFileSchema(...)"
        thrown.kind shouldBe "jsonFileSchema(...)"
        thrown.message.orEmpty().lines().last() shouldBe "Give each a distinct name, as in \"<what it checks>\".jsonFileSchema(...)."
    }
})
