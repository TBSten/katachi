package me.tbsten.katachi.script.internal

private val DEPENDENCY_STYLE_TYPE = ChoiceType(
    "DependencyStyle",
    "How `katachi scaffold --deps` writes the dependencies of the verification module",
    listOf(
        ChoiceValue("catalog", "Adds the libraries to `gradle/libs.versions.toml` and refers to them as `libs.katachi`"),
        ChoiceValue("literal", "Writes the coordinates into `build.gradle.kts`"),
    ),
)

private val LANG = OptionSpec(
    "--lang",
    OptionKind.Choice(LANG_TYPE),
    doc = "the language of the command's messages",
    param = "lang",
    sample = "ja",
    katachiDefault = KatachiDefault.Lang,
)

/** [MODULE_DIR] of the commands that use the module scaffold made: the same place, read rather than written. */
private val EXISTING_MODULE_DIR = OptionSpec(
    "--module-dir",
    OptionKind.Path,
    doc = "where the verification module is, relative to the Gradle root. Without it, `meta.moduleDir` of the check list, then `architecture-test`",
    param = "path",
    paramDoc = "Such as `static-analysis/katachi`.",
    katachiDefault = KatachiDefault.ModuleDir,
)

internal val COMMAND_SPECS: List<CommandSpec> = listOf(
    CommandSpec(
        "doctor",
        listOf(LANG),
        doc = "checks the JDK Gradle uses, the project's Kotlin version and whether git is there",
    ),
    CommandSpec(
        "scaffold",
        listOf(
            OptionSpec(
                "--package",
                OptionKind.Text,
                doc = "the package of the app",
                param = "name",
                paramDoc = "Such as `com.example.app`.",
                sample = "me.tbsten.katachi.sample",
                required = true,
                katachiDefault = KatachiDefault.Package,
            ),
            OptionSpec(
                "--katachi",
                OptionKind.Text,
                doc = "the katachi version to depend on. Without it, the version of this katachi command",
                param = "version",
                paramDoc = "Such as `0.4.0`.",
                katachiDefault = KatachiDefault.Version,
            ),
            OptionSpec(
                "--kotlin",
                OptionKind.Text,
                doc = "the Kotlin version. Without it, the one found in the project",
                param = "version",
                paramDoc = "Such as `2.2.21`.",
            ),
            OptionSpec("--no-konsist", OptionKind.Flag, doc = "lays the module out without katachi-konsist, so `ktFileContent { }` is not available"),
            MODULE_DIR,
            OptionSpec(
                "--test-framework",
                OptionKind.Choice(TEST_FRAMEWORK_TYPE),
                doc = "the framework the generated tests use",
                param = "framework",
                sample = "kotest",
            ),
            OptionSpec("--deps", OptionKind.Choice(DEPENDENCY_STYLE_TYPE), doc = "how the dependencies are written", param = "style"),
            OptionSpec("--force", OptionKind.Flag, doc = "overwrites an existing verification module"),
            OptionSpec("--dry-run", OptionKind.Flag, doc = "prints what would be written, and writes nothing"),
        ),
        doc = "creates the verification module and adds it to the build",
    ),
    CommandSpec(
        "lint",
        listOf(EXISTING_MODULE_DIR),
        doc = "lists what in the definition looks off: a Role with files of several kinds, flat groups and the like",
    ),
)

internal fun commandSpec(name: String): CommandSpec = COMMAND_SPECS.first { it.name == name }

/** What [parseArgs] read: option values by name, the flags given, the positionals and what came after `--`. */
internal class ParsedArgs(
    /** The subcommand picked (`get` of `data get`); null for a command without subcommands. */
    val subcommand: String?,
    private val values: Map<String, String>,
    private val flags: Set<String>,
    val positionals: List<String>,
    val passthrough: List<String>,
) {
    fun value(name: String): String? = values[name]

    fun has(name: String): Boolean = name in flags || name in values

    fun withSubcommand(name: String): ParsedArgs = ParsedArgs(name, values, flags, positionals, passthrough)
}
