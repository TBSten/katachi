package me.tbsten.katachi.test.dsl

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContainKey
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import me.tbsten.katachi.dsl.Documented
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.test.docs.documents

/** The shape of the declarations gradle() adds. */
class GradleGroupDeclarationSpec : FreeSpec({
    "宣言の形" - {
        "1つの group の下に、ファイルの種類ごとに1つの役割が並ぶ" {
            architecture { gradle() }.allRoles.map { it.qualifiedName } shouldContainExactly listOf(
                "Gradle.SettingsScript",
                "Gradle.BuildScript",
                "Gradle.GradleProperties",
                "Gradle.VersionCatalog",
                "Gradle.DaemonJvmProperties",
                "Gradle.GradleWrapper.LauncherScript",
                "Gradle.GradleWrapper.WrapperJar",
                "Gradle.GradleWrapper.WrapperProperties",
            )
        }

        "group も役割もすべて documented = false を自分で持つ" {
            val arch = architecture { gradle() }
            arch.allGroups.map { it[Documented] }.distinct() shouldBe listOf(false)
            arch.allRoles.map { it[Documented] }.distinct() shouldBe listOf(false)
        }

        "生成されるドキュメントに Gradle のページが出ない" {
            val documents = architecture {
                gradle()
                "UseCase".role { layout { "src" / "*UseCase.kt".file() } }
            }.documents()
            documents shouldContainKey "README.md"
            documents.keys.filter { it.startsWith("Gradle") }.shouldBeEmpty()
            documents shouldNotContainKey "Gradle/README.md"
            documents.getValue("README.md") shouldNotContain "Gradle"
        }
    }
})
