package me.tbsten.katachi.test.template

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.files.internal.RealFileSystem
import me.tbsten.katachi.processor.internal.RealArchitectureProcessContext
import me.tbsten.katachi.processor.KatachiUnknownProcessorArgException
import me.tbsten.katachi.processor.internal.checkNoUnknownArgs
import me.tbsten.katachi.processor.internal.process
import me.tbsten.katachi.template.GenerateCodeFromTemplate
import me.tbsten.katachi.template.KatachiAmbiguousTemplateException
import me.tbsten.katachi.template.KatachiDuplicateTemplateOutputException
import me.tbsten.katachi.template.KatachiExistingTemplateFileException
import me.tbsten.katachi.template.KatachiInvalidTemplateSetArgException.Problem
import me.tbsten.katachi.template.KatachiInvalidTemplateSpecifierException
import me.tbsten.katachi.template.KatachiTemplateSetParameterValueException
import me.tbsten.katachi.template.KatachiUnknownTemplateException
import me.tbsten.katachi.template.OnExisting
import me.tbsten.katachi.dsl.template
import me.tbsten.katachi.test.check.architectureOf
import me.tbsten.katachi.test.dsl.files.ForbiddenFileSystem

/** The set's values, how the specifier is read, writing, and argument names. */
class TemplateSetGenerationArgsSpec : FreeSpec({
    "組の値" - {
        "値が無い・読めないは両方まとめて KatachiTemplateSetParameterValueException" {
            val arch = templateSetArchitecture {
                val name by stringParameter()
                val withState by booleanParameter(default = true)
                template("feature.FeatureViewModel") { arg("name", name); arg("withState", withState) }
            }

            val missing = shouldThrow<KatachiTemplateSetParameterValueException> { arch.generated(set, mapOf("withState" to "maybe")) }

            missing.missing shouldContainExactly listOf("name")
            missing.invalid shouldBe mapOf("withState" to "maybe")
            missing.accepted["withState"] shouldBe "true or false"
            missing.message!! shouldContain "--arg name=<value>"
        }

        "メンバが読まない組のパラメータでも、既定値が無ければ必須" {
            val arch = templateSetArchitecture {
                val unused by stringParameter()
                template("feature.FeatureScreen") { arg("name", "Home") }
            }

            shouldThrow<KatachiTemplateSetParameterValueException> { arch.generated(set) }.missing shouldContainExactly listOf("unused")
        }
    }

    "指定の読み方" - {
        val arch = templateSetArchitecture {
            template("feature.FeatureScreen") { arg("name", "Home") }
        }

        "group を省いた組の名前でも当たる" {
            arch.generatedPaths("NewFeature") shouldContainExactly listOf("feature/HomeScreen.kt")
        }

        "組と他の指定を混ぜる・組を 2 つ並べるは TemplateSetNotAlone" {
            val twoSets = templateSetArchitecture { template("feature.FeatureScreen") { arg("name", "A") } }
            shouldThrow<KatachiInvalidTemplateSpecifierException> {
                twoSets.generated(listOf(set, "feature.FeatureScreen"))
            }.problem shouldBe KatachiInvalidTemplateSpecifierException.Problem.TemplateSetNotAlone
            shouldThrow<KatachiInvalidTemplateSpecifierException> {
                twoSets.generated(listOf(set, "NewFeature"))
            }.problem shouldBe KatachiInvalidTemplateSpecifierException.Problem.TemplateSetNotAlone
        }

        "テンプレートとしても読める名前は KatachiAmbiguousTemplateException で、候補に組とテンプレートが並ぶ" {
            val clash = architectureOf {
                "FeatureScreen".role { layout { "a" / "A.kt".file().template { "// a" } } }
                "feature".group {
                    "x".role { layout { "x" / "X.kt".file().template { "// x" } } }
                    "FeatureScreen".templateSet { template("x") }
                }
            }

            val thrown = shouldThrow<KatachiAmbiguousTemplateException> { clash.generated("FeatureScreen") }

            thrown.candidates shouldContainExactly listOf("FeatureScreen", "feature.FeatureScreen")
        }

        "どれにも当たらない指定では、宣言された組が並ぶ" {
            val thrown = shouldThrow<KatachiUnknownTemplateException> { arch.generated("Nope") }

            thrown.declaredTemplateSets shouldContainExactly listOf(set)
            thrown.message!! shouldContain "Declared template sets:"
        }
    }

    "書き込み" - {
        val arch = templateSetArchitecture {
            template("feature.FeatureScreen") { arg("name", "Home") }
            template("feature.FeatureViewModel") { arg("name", "Home") }
        }
        val args = { onExisting: OnExisting ->
            GenerateCodeFromTemplate.Args(template = listOf(set), onExisting = onExisting)
        }

        "2 つのメンバが同じパスを作ると KatachiDuplicateTemplateOutputException" {
            // 同じ Role を 2 回書くのは定義の評価で止まるので、パスが重なる別の Role を 2 つ用意する。
            val overlap = architectureOf {
                "a".group { "A".role { layout { "shared" / "File.kt".file().template(id = "a") { "// a" } } } }
                "b".group { "B".role { layout { "shared" / "File.kt".file().template(id = "b") { "// b" } } } }
                "Both".templateSet { template("a.A.a"); template("b.B.b") }
            }

            val thrown = shouldThrow<KatachiDuplicateTemplateOutputException> { overlap.generated("Both") }

            thrown.path shouldBe "shared/File.kt"
            thrown.templates shouldContainExactly listOf("a.A.a", "b.B.b")
        }

        "メンバの 1 つが既存ファイルに当たると、fail では何も書かず、skip では何も書かず成功、overwrite では全部書く" {
            withTempProject { dir ->
                dir.resolve("feature").mkdirs()
                dir.resolve("feature/HomeViewModel.kt").writeText("// already here")

                shouldThrow<KatachiExistingTemplateFileException> {
                    arch.process(GenerateCodeFromTemplate, args(OnExisting.Fail), RealFileSystem(dir)).getOrThrow()
                }
                dir.relativeFilePaths() shouldContainExactly listOf("feature/HomeViewModel.kt", "gradlew")

                arch.process(GenerateCodeFromTemplate, args(OnExisting.Skip), RealFileSystem(dir)).getOrThrow()
                dir.relativeFilePaths() shouldContainExactly listOf("feature/HomeViewModel.kt", "gradlew")
                dir.resolve("feature/HomeViewModel.kt").readText() shouldBe "// already here"

                arch.process(GenerateCodeFromTemplate, args(OnExisting.Overwrite), RealFileSystem(dir)).getOrThrow()
                dir.relativeFilePaths() shouldContainExactly listOf("feature/HomeScreen.kt", "feature/HomeViewModel.kt", "gradlew")
                dir.resolve("feature/HomeViewModel.kt").readText() shouldBe "vm Home state=true size=1"
            }
        }
    }

    "undeclaredArgNames は組のパラメータの名前だけを答える" {
        val arch = templateSetArchitecture {
            val name by stringParameter()
            val withState by booleanParameter(default = true)
            template("feature.FeatureViewModel") { arg("name", name); arg("withState", withState) }
        }
        val context = RealArchitectureProcessContext(
            architecture = arch,
            args = Unit,
            fileSystem = ForbiddenFileSystem,
            rawArgs = mapOf("template" to set, "name" to "Home"),
        )

        // メンバの capture (name) と組の name が同名でも、答えは組の宣言どおり。メンバの size は含まれない。
        val answered = GenerateCodeFromTemplate.undeclaredArgNames(context)
        answered shouldBe setOf("name", "withState")
        ("size" in answered) shouldBe false
    }

    "メンバのパラメータ (size) を --arg で直接渡すと、processor の未知の引数として拒まれる" {
        val arch = templateSetArchitecture {
            val name by stringParameter()
            template("feature.FeatureViewModel") { arg("name", name) }
        }
        val context = RealArchitectureProcessContext(
            architecture = arch,
            args = Unit,
            fileSystem = ForbiddenFileSystem,
            rawArgs = mapOf("template" to set, "name" to "Home", "size" to "3"),
        )

        val thrown = shouldThrow<KatachiUnknownProcessorArgException> {
            checkNoUnknownArgs(listOf("template" to GenerateCodeFromTemplate), context, context.rawArgs)
        }

        thrown.unknown shouldBe setOf("size")
        ("name" in thrown.known) shouldBe true
        ("size" in thrown.known) shouldBe false
    }
})
