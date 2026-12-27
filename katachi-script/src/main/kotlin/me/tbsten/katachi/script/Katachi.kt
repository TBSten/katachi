package me.tbsten.katachi.script

import java.nio.file.Path
import me.tbsten.katachi.script.command.CommandRunner
import me.tbsten.katachi.script.command.KatachiCommand
import me.tbsten.katachi.script.internal.RawCommand
import me.tbsten.katachi.script.option.Lang

/**
 * The `katachi` command, for a `.main.kts` that builds its subcommands instead of typing them.
 *
 * Every subcommand of `katachi` has a builder: `katachi.doctor`, `katachi.scaffold` and `katachi.lint`,
 * named as the command line spells them. Each starts from the defaults given here, and every option method
 * returns a new value, so one [Katachi] can hand out any number of commands. A command prints as
 * the line you would type, and [KatachiCommand.execute] runs it.
 *
 * ## Example 1: lay out the verification module from a script
 *
 * ```kt
 * @file:DependsOn("me.tbsten.katachi:katachi-script:<version>")
 *
 * import me.tbsten.katachi.script.*
 *
 * val katachi = Katachi(defaultPackage = "com.example.app")
 *
 * executeCommands(
 *     katachi.doctor.lang(ja),
 *     katachi.scaffold.`test-framework`(kotest),
 * )
 * ```
 *
 * @property defaultPackage Puts `--package <defaultPackage>` on every [scaffold]. Null or empty leaves it unset.
 * @property katachiVersion Puts `--katachi <katachiVersion>` on every [scaffold]. Null leaves the choice to the command.
 * @property moduleDir Puts `--module-dir <moduleDir>` on every command that takes it: [scaffold] and [lint].
 * @property lang Puts `--lang <lang>` on every command that takes it: [doctor].
 * @property cwd Where the commands run. Null is the current directory of the JVM; in a `*.katachi.kts` it starts as the directory of the script.
 * @property runner How [KatachiCommand.execute] runs a command: [CommandRunner.InProcess] by default.
 * @property echo Whether [KatachiCommand.execute] prints `$ katachi ...` before it runs, as `make` does.
 * @constructor Takes the defaults. Every one of them can be left out.
 * @see KatachiCommand
 * @see commands
 * @featured
 */
public class Katachi(
    public val defaultPackage: String? = null,
    public val katachiVersion: String? = null,
    public val moduleDir: String? = null,
    public val lang: Lang? = null,
    public val cwd: Path? = null,
    public val runner: CommandRunner = CommandRunner.InProcess,
    public val echo: Boolean = true,
) {
    /**
     * Any subcommand, written out as it is typed: `command("doctor", "--lang", "en")` is
     * `katachi doctor --lang en` on the command line.
     *
     * For a subcommand or an option newer than this `katachi-script`; every subcommand it knows has a builder.
     *
     * ## Example 1: write a subcommand out as it is typed
     *
     * ```kt
     * katachi.command("doctor", "--lang", "en").execute()
     * ```
     *
     * @param arguments Everything after `katachi`.
     */
    public fun command(vararg arguments: String): KatachiCommand = RawCommand(this, arguments.toList())
}
