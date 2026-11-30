package me.tbsten.katachi.intellij.ide.authoring.livetemplate

import me.tbsten.katachi.intellij.model.CaptureRef

/**
 * The live templates of liveTemplates/katachi.xml, expanded in a real Kotlin editor: the name each one takes from the file,
 * the imports the shortened names add, and that the expansion has no error. The katachi API is a stub with the same names
 * (the light project has no katachi jar), so these prove the shape and the imports; the samples compile the real thing.
 */
internal class KatachiLiveTemplatesTest : KatachiLiveTemplatesTestBase() {
    fun `test katachirole は ファイル名から Role 名と関数名を採り DeclarationContainerScope を import する`() {
        val expansion = expand("ServiceRole.kt", "katachirole")

        assertEquals(setOf("me.tbsten.katachi.dsl.DeclarationContainerScope"), expansion.imports)
        assertEquals(
            """
            fun DeclarationContainerScope.service() = "Service".role {
                title = "Service"
                summary = ""
                layout {
                }
            }
            """.trimIndent(),
            expansion.body,
        )
        assertNoErrors()
    }

    fun `test katachigroup は ファイル名から group 名と xxxGroup の関数名を採る`() {
        val expansion = expand("DomainGroup.kt", "katachigroup")

        assertEquals(setOf("me.tbsten.katachi.dsl.DeclarationContainerScope"), expansion.imports)
        assertEquals(
            """
            fun DeclarationContainerScope.domainGroup() = "Domain".group {
                title = "Domain"
                summary = ""
            }
            """.trimIndent(),
            expansion.body,
        )
        assertNoErrors()
    }

    fun `test 接尾辞の無いファイル名は 名前全体を大文字で始めて使う`() {
        val expansion = expand("useCase.kt", "katachirole")

        assertTrue(expansion.body, expansion.body.startsWith("fun DeclarationContainerScope.useCase() = \"UseCase\".role {"))
    }

    fun `test katachiarchitecture は projectArchitecture に architecture を入れる`() {
        val expansion = expand("ProjectArchitecture.kt", "katachiarchitecture")

        assertEquals(setOf("me.tbsten.katachi.dsl.architecture"), expansion.imports)
        assertEquals(
            """
            val projectArchitecture = architecture {
            }
            """.trimIndent(),
            expansion.body,
        )
        assertNoErrors()
    }

    fun `test katachifilecontent は Role の名前の xxxFileContent に ktFileContent を切り出す`() {
        val expansion = expand("ServiceRole.kt", "katachifilecontent")

        assertEquals(
            setOf(
                "me.tbsten.katachi.ExperimentalKatachiApi",
                "me.tbsten.katachi.dsl.RoleScope",
                "me.tbsten.katachi.konsist.declarations.ktFileContent",
            ),
            expansion.imports,
        )
        assertEquals(
            """
            @OptIn(ExperimentalKatachiApi::class)
            private fun RoleScope.serviceFileContent() = ktFileContent {
                `package`("**")
                required(`class`, fileName) {
                }
            }
            """.trimIndent(),
            expansion.body,
        )
        assertNoErrors()
    }

    fun `test katachifilecontent は Role が持つファイルから package と import と宣言の行を埋める`() {
        openRoleHolding(
            "repo/*Service.kt",
            emptyList(),
            mapOf(
                "repo/UserService.kt" to "package com.example.service\n\nimport kotlinx.coroutines.flow.Flow\n\nclass UserService(private val repository: Any) {\n    fun find(): Flow<Int>? = null\n}\n",
                "repo/OrderService.kt" to "package com.example.service\n\nimport com.example.model.Order\n\nprivate val limit = 3\n\nclass OrderService\n",
            ),
        )

        val expansion = expandHere("katachifilecontent")

        assertEquals(
            """
            @OptIn(ExperimentalKatachiApi::class)
            private fun RoleScope.serviceFileContent() = ktFileContent {
                `package`("com.example.service")
                `import`("com.example.model.Order")
                `import`("kotlinx.coroutines.flow.Flow")
                required(`class`, fileName) {
                    allow(anythingElse)
                }
                allow(private, `val`, "limit")
            }
            """.trimIndent(),
            expansion.body,
        )
        assertNoErrors()
    }

    fun `test katachitemplate は Role のファイルを capture の値を参照に置き換えて本文にする`() {
        openRoleHolding(
            "repo/*/*Service.kt",
            listOf(CaptureRef("feature", 1), CaptureRef("name", 2)),
            mapOf(
                "repo/user/ProfileService.kt" to "class ProfileService // user",
                "repo/order/OrderListService.kt" to "class OrderListService {\n    // a longer file\n    // is not the shortest\n}",
            ),
        )

        val expansion = expandHere("katachitemplate")

        assertEquals(
            "@OptIn(ExperimentalKatachiApi::class)\n" +
                "private fun TemplateScope.serviceTemplate(): String {\n" +
                "    val feature = captureValue(\"feature\")\n" +
                "    val name = captureValue(\"name\")\n" +
                "    return \"\"\"\n" +
                "    class \${name}Service // \${feature}\n" +
                "    \"\"\".trimIndent() + \"\\n\"\n" +
                "}",
            expansion.body,
        )
        assertNoErrors()
    }
}
