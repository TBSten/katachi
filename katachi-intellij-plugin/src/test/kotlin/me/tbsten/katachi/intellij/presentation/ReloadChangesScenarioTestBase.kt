package me.tbsten.katachi.intellij.presentation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import me.tbsten.katachi.intellij.model.TemplateId
import me.tbsten.katachi.intellij.testing.ContractFixtures
import me.tbsten.katachi.intellij.testing.ManualDispatcher
import me.tbsten.katachi.intellij.testing.ScenarioHarness
import me.tbsten.katachi.intellij.testing.module

abstract class ReloadChangesScenarioTestBase {
    internal val base = ContractFixtures.json("arch-a")

    /** arch-a where Repository's `item` is an Int instead of a String. */
    internal val itemAsInt = base.replaceFirst(
        "\"name\": \"item\",\n          \"kind\": \"StringParameter\",\n          \"typeName\": \"String\",\n          \"default\": \"String\"",
        "\"name\": \"item\",\n          \"kind\": \"IntParameter\",\n          \"typeName\": \"Int\",\n          \"default\": \"1\"",
    ).also { check(it != base) { "the fixture's item parameter moved" } }

    /** arch-a without `misc/NoArgs`. */
    internal val withoutNoArgs = withoutTemplate(withoutTemplate(base, "misc.NoArgs"), "misc.NoArgs")

    internal val archB = module(":arch-b")

    internal val archBRepository = TemplateId(archB.id, "data.Repository")

    /** Runs [body] on a [ManualDispatcher]: each `runAll()` plays every queued step to the end, with no real time involved. */
    internal fun manual(body: (ManualDispatcher, ScenarioHarness) -> Unit) {
        val dispatcher = ManualDispatcher()
        val scope = CoroutineScope(dispatcher + Job())
        try {
            body(dispatcher, ScenarioHarness(scope, ioDispatcher = dispatcher))
        } finally {
            scope.cancel()
        }
    }
}

/** [json] without the first object whose `roleName` is [roleName] (in `templates` or `details`), found by matching braces. */
internal fun withoutTemplate(json: String, roleName: String): String {
    val key = json.indexOf("\"roleName\": \"$roleName\"")
    check(key >= 0) { "no $roleName" }
    val start = json.lastIndexOf('{', key)
    var depth = 0
    var end = start
    while (true) {
        when (json[end]) {
            '{' -> depth++
            '}' -> if (--depth == 0) break
        }
        end++
    }
    // Drop the comma that separated it from the next element, or the one before it when it was last.
    val after = json.substring(end + 1)
    return if (after.trimStart().startsWith(",")) {
        json.substring(0, start) + after.trimStart().removePrefix(",")
    } else {
        json.substring(0, start).trimEnd().removeSuffix(",") + after
    }
}
