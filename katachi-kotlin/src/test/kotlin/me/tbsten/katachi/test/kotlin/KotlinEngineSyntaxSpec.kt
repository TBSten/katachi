package me.tbsten.katachi.test.kotlin

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import me.tbsten.katachi.kotlin.engine.internal.KotlinBodyKind
import me.tbsten.katachi.kotlin.engine.internal.KotlinDeclarationFacts
import me.tbsten.katachi.kotlin.engine.internal.KotlinDeclarationKind

/** What the engine reads off one file without resolving anything: the facts `ktFileContent` is judged on today. */
class KotlinEngineSyntaxSpec : FreeSpec({
    "構文だけの読み取り" - {
        val facts = engine().readSyntax(
            "src/main/kotlin/com/example/UserRepository.kt",
            """
            @file:Suppress("unused")

            package com.example

            import com.example.model.*
            import kotlinx.coroutines.flow.Flow as F

            /** Loads users. */
            @Singleton
            internal abstract class UserRepository<T : Any>(
                private val dao: Dao,
                @Named("io") var retries: Int = 3,
            ) : Base(dao), Closeable by dao {
                // Not part of the declaration.
                val cache: Map<String, User> by lazy { emptyMap() }

                var count: Int = 0
                    private set

                context(logger: Logger)
                suspend fun <reified R> T.load(id: Int, vararg tags: String = arrayOf()): F<R> where R : Comparable<R> = TODO()

                abstract fun close()

                init { count++ }

                constructor() : this(Dao())

                companion object {
                    const val LIMIT = 10
                }
            }

            enum class Mode { Fast, Slow }

            typealias Users = List<User>

            val String.shout: String get() = uppercase()
            """.trimIndent(),
        )
        val repository = facts.declarations.first()
        val members = repository.members.orEmpty()

        fun member(name: String): KotlinDeclarationFacts = members.single { it.name == name }

        "package・import・ファイルのアノテーションを行つきで読む" {
            facts.packageName shouldBe "com.example"
            facts.packageLine shouldBe 3
            facts.imports.map { Triple(it.path, it.alias, it.isWildcard) } shouldBe listOf(
                Triple("com.example.model", null, true),
                Triple("kotlinx.coroutines.flow.Flow", "F", false),
            )
            facts.imports.map { it.line } shouldBe listOf(5, 6)
            facts.fileAnnotations.map { it.text to it.line } shouldBe listOf("@file:Suppress(\"unused\")" to 1)
            facts.syntaxErrorCount shouldBe 0
        }

        "トップレベルの宣言を種類・名前の順で読む" {
            facts.declarations.map { it.kind to it.name } shouldBe listOf(
                KotlinDeclarationKind.Class to "UserRepository",
                KotlinDeclarationKind.Class to "Mode",
                KotlinDeclarationKind.TypeAlias to "Users",
                KotlinDeclarationKind.Val to "shout",
            )
        }

        "クラスの行は KDoc でなく最初のアノテーションを指し、修飾子・型パラメータ・スーパータイプを書かれたとおりに持つ" {
            repository.line shouldBe 9
            repository.hasKDoc shouldBe true
            repository.modifiers shouldBe listOf("internal", "abstract")
            repository.annotations.map { it.text } shouldBe listOf("@Singleton")
            repository.typeParameters.map { it.name to it.bounds.map { bound -> bound.text } } shouldBe listOf("T" to listOf("Any"))
            repository.supertypes.map { it.text } shouldBe listOf("Base", "Closeable")
        }

        "primary constructor の引数と、そこで宣言したプロパティを読む" {
            val constructor = repository.primaryConstructor
            constructor?.isWritten shouldBe true
            constructor?.parameters?.map { listOf(it.name, it.type?.text, it.valOrVar, it.defaultValue) } shouldBe listOf(
                listOf("dao", "Dao", "val", null),
                listOf("retries", "Int", "var", "3"),
            )
            members.filter { it.inPrimaryConstructor }.map { Triple(it.kind, it.name, it.modifiers) } shouldBe listOf(
                Triple(KotlinDeclarationKind.Val, "dao", listOf("private")),
                Triple(KotlinDeclarationKind.Var, "retries", emptyList()),
            )
        }

        "メンバは書かれた順で、init・constructor・companion も並ぶ" {
            members.filterNot { it.inPrimaryConstructor }.map { it.kind to it.name } shouldBe listOf(
                KotlinDeclarationKind.Val to "cache",
                KotlinDeclarationKind.Var to "count",
                KotlinDeclarationKind.Function to "load",
                KotlinDeclarationKind.Function to "close",
                KotlinDeclarationKind.Init to "init",
                KotlinDeclarationKind.Constructor to "constructor",
                KotlinDeclarationKind.Object to "Companion",
            )
        }

        "プロパティの委譲・setter の修飾子を読む" {
            member("cache").property?.delegate shouldBe "lazy { emptyMap() }"
            member("cache").type?.text shouldBe "Map<String, User>"
            member("count").property?.hasSetter shouldBe true
            member("count").property?.setterModifiers shouldBe listOf("private")
        }

        "関数の context・receiver・引数・戻り値・where・本体の形を読む" {
            val load = member("load")
            load.modifiers shouldBe listOf("suspend")
            load.contextParameters.map { it.name to it.type?.text } shouldBe listOf("logger" to "Logger")
            load.receiverType?.text shouldBe "T"
            load.parameters?.map { Triple(it.name, it.type?.text, it.modifiers) } shouldBe listOf(
                Triple("id", "Int", emptyList()),
                Triple("tags", "String", listOf("vararg")),
            )
            load.type?.text shouldBe "F<R>"
            load.typeParameters.single().let { it.modifiers to it.bounds.map { bound -> bound.text } } shouldBe
                (listOf("reified") to listOf("Comparable<R>"))
            load.body shouldBe KotlinBodyKind.Expression
            member("close").body shouldBe KotlinBodyKind.None
        }

        "enum の項目・typealias・拡張プロパティを読む" {
            val (mode, users, shout) = facts.declarations.drop(1)
            mode.modifiers shouldBe listOf("enum")
            mode.members?.map { it.kind to it.name } shouldBe
                listOf(KotlinDeclarationKind.EnumEntry to "Fast", KotlinDeclarationKind.EnumEntry to "Slow")
            users.type?.text shouldBe "List<User>"
            shout.receiverType?.text shouldBe "String"
            shout.type?.text shouldBe "String"
            shout.property?.hasGetter shouldBe true
        }

        "構文だけなので、型は何にも解決されない" {
            repository.supertypes.mapNotNull { it.resolved }.shouldBeEmpty()
        }
    }

    "読めないところのあるファイルも、読めたぶんを返す" {
        val facts = engine().readSyntax("Broken.kt", "class A {\n    fun f( = 1\n}\nclass B")

        facts.declarations.map { it.name } shouldBe listOf("A", "B")
        (facts.syntaxErrorCount > 0) shouldBe true
    }

    "BOM つきのファイルも package を読む" {
        engine().readSyntax("Bom.kt", "\uFEFFpackage com.example\n\nclass A").packageName shouldBe "com.example"
    }
})
