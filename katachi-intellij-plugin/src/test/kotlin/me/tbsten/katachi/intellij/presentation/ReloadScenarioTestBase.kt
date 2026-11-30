package me.tbsten.katachi.intellij.presentation

import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.ScenarioHarness

abstract class ReloadScenarioTestBase {
    internal val base = ContractFixtures.json("arch-a")

    /** arch-a with a required `entity` parameter added to Repository. */
    internal val withEntity = base
        .replaceFirst("\"parameterNames\": [", "\"parameterNames\": [\"entity\", ")
        .replaceFirst(
            "\"parameters\": [",
            "\"parameters\": [{\"name\": \"entity\", \"kind\": \"StringParameter\", \"typeName\": \"String\", \"default\": null, " +
                "\"acceptedValues\": [], \"isRequired\": true, \"previewValue\": \"\${entity}\", \"previewValueSource\": \"Placeholder\"}, ",
        )

    /** arch-a with a template `misc.Added` at the end of the list. */
    internal val withAdded = base
        .replaceFirst(
            "\"templates\": [",
            "\"templates\": [{\"template\": \"misc.Added\", \"id\": null, \"title\": \"Added\", \"roleName\": \"misc.Added\", \"summary\": null, \"parameterNames\": [], \"conflict\": false}, ",
        )
        .replaceFirst(
            "\"details\": [",
            "\"details\": [{\"template\": \"misc.Added\", \"id\": null, \"title\": \"Added\", \"roleName\": \"misc.Added\", \"summary\": null, \"parameters\": [], " +
                "\"files\": [{\"pattern\": \"Added.kt\", \"fileName\": \"Added.kt\", \"path\": \"Added.kt\", \"captures\": [], \"parameters\": [], \"content\": \"\"}], \"branches\": [], \"exampleCommand\": \"x\"}, ",
        )

    /** arch-a where `misc.Broken`'s preview works now. */
    internal val brokenFixed = base
        .replace("\"conflict\": true", "\"conflict\": false")
        .replaceFirst(
            "\"details\": [",
            "\"details\": [{\"template\": \"misc.Broken\", \"id\": null, \"title\": \"Broken\", \"roleName\": \"misc.Broken\", \"summary\": null, \"parameters\": [{\"name\": \"name\", \"kind\": \"StringParameter\", " +
                "\"typeName\": \"String\", \"default\": null, \"acceptedValues\": [], \"isRequired\": true, \"previewValue\": \"\${name}\", \"previewValueSource\": \"Placeholder\"}], " +
                "\"files\": [{\"pattern\": \"misc/\${name}Broken.kt\", \"fileName\": \"\${name}Broken.kt\", \"path\": \"misc/\${name}Broken.kt\", \"captures\": [], \"parameters\": [\"name\"], \"content\": \"\"}], \"branches\": [], \"exampleCommand\": \"x\"}, ",
        )

    internal fun ScenarioHarness.fillRepository() {
        check(repository)
        input(repository, "name", "User")
    }

    /** The fixture module is katachi 0.2.x, so the list always carries T-8's band; this scenario is about the others. */
    internal fun ScenarioHarness.bandsOfThisScenario() = ui().banners.filterNot { it.dismiss == KatachiIntent.DismissTooOld }
}
