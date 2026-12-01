package me.tbsten.katachi.script.internal

internal val LANG_TYPE = ChoiceType(
    "Lang",
    "The language of the command's own messages",
    listOf(ChoiceValue("en", "English"), ChoiceValue("ja", "Japanese")),
)

internal val TEST_FRAMEWORK_TYPE = ChoiceType(
    "TestFramework",
    "The test framework `katachi scaffold --test-framework` lays the verification module out for",
    listOf(
        ChoiceValue("junit5", "JUnit 5"),
        ChoiceValue("kotest", "Kotest, with the test written as a `FunSpec` like `kotest-fun`"),
        // Kotest in one spec style each (KATACHI-301): `kotest-<style>` writes a `<Style>Spec`.
        ChoiceValue("kotest-fun", "Kotest `FunSpec`: `test(\"...\") { }`"),
        ChoiceValue("kotest-string", "Kotest `StringSpec`: `\"...\" { }`"),
        ChoiceValue("kotest-should", "Kotest `ShouldSpec`: `should(\"...\") { }`"),
        ChoiceValue("kotest-describe", "Kotest `DescribeSpec`: `describe(\"...\") { it(\"...\") { } }`"),
        ChoiceValue("kotest-behavior", "Kotest `BehaviorSpec`: `Given(\"...\") { Then(\"...\") { } }`"),
        ChoiceValue("kotest-word", "Kotest `WordSpec`: `\"...\" should { \"...\" { } }`"),
        ChoiceValue("kotest-free", "Kotest `FreeSpec`: `\"...\" { }`"),
        ChoiceValue("kotest-feature", "Kotest `FeatureSpec`: `feature(\"...\") { scenario(\"...\") { } }`"),
        ChoiceValue("kotest-expect", "Kotest `ExpectSpec`: `context(\"...\") { expect(\"...\") { } }`"),
        ChoiceValue("kotest-annotation", "Kotest `AnnotationSpec`: a `@Test` function, as in JUnit"),
    ),
)

internal val MODULE_DIR = OptionSpec(
    "--module-dir",
    OptionKind.Path,
    doc = "where the verification module goes, relative to the Gradle root",
    param = "path",
    paramDoc = "Such as `static-analysis/katachi`.",
    katachiDefault = KatachiDefault.ModuleDir,
)

internal val KATACHI = OptionSpec("--katachi", OptionKind.Text, param = "version", paramDoc = "Such as `0.4.0`.", katachiDefault = KatachiDefault.Version)
