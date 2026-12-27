package me.tbsten.katachi.intellij.presentation.gutter

/**
 * [GutterStrings] over a message lookup: the key of each text is written here once, and an implementation only says where
 * the texts come from (the IDE's bundle, or the properties files). A count is passed as text, so `1234` is not shown `1,234`.
 *
 * ```kotlin
 * val strings = object : MessageGutterStrings() {
 *     override fun message(key: String, vararg args: Any) = lookup(key, *args)
 * }
 * ```
 */
internal abstract class MessageGutterStrings : GutterStrings {
    /** The text of [key] with `{0}`, `{1}` ... replaced by [args]. */
    protected abstract fun message(key: String, vararg args: Any): String

    override val staleSuffix get() = message("gutter.stale.suffix")
    override fun reloadFailed(summary: String) = message("gutter.tooltip.reloadFailed", summary)
    override val failureCompilation get() = message("gutter.tooltip.failure.compilation")
    override val failureTaskNotFound get() = message("gutter.tooltip.failure.taskNotFound")
    override val failureArchitectureNotSet get() = message("gutter.tooltip.failure.architectureNotSet")
    override val failureProcessorRejected get() = message("gutter.tooltip.failure.processorRejected")
    override val failureDefinitionRejected get() = message("gutter.tooltip.failure.definitionRejected")
    override val failureGradle get() = message("gutter.tooltip.failure.gradle")
    override val failureJsonMissing get() = message("gutter.tooltip.failure.jsonMissing")
    override val failureJsonMalformed get() = message("gutter.tooltip.failure.jsonMalformed")
    override val failureJsonIncompatible get() = message("gutter.tooltip.failure.jsonIncompatible")
    override val failureCancelled get() = message("gutter.tooltip.failure.cancelled")
    override val notComputed get() = message("gutter.tooltip.notComputed")
    override fun allowedBy(rule: String) = message("gutter.tooltip.allowedBy", rule)
    override fun membersRejected(count: Int) = message("gutter.tooltip.membersRejected", count)
    override fun prohibitedBy(rule: String) = message("gutter.tooltip.prohibitedBy", rule)
    override fun mismatched(rule: String) = message("gutter.tooltip.mismatched", rule)
    override val unexpected get() = message("gutter.tooltip.unexpected")
    override fun judgedByNewer(verdict: String) = message("gutter.tooltip.judgedByNewer", verdict)
    override val unrecordedRule get() = message("gutter.rule.unrecorded")

    override val stateAllowed get() = message("gutter.menu.state.allowed")
    override fun stateMembersRejected(count: Int) = message("gutter.menu.state.membersRejected", count)
    override val stateRejected get() = message("gutter.menu.state.rejected")
    override val stateNotComputed get() = message("gutter.menu.state.notComputed")
    override fun stateJudgedByNewer(verdict: String) = message("gutter.menu.state.judgedByNewer", verdict)
    override val declarationSection get() = message("gutter.menu.section.declaration")
    override val menuReloadToSee get() = message("gutter.menu.reloadToSee")
    override fun goToAllowingRule(rule: String) = message("gutter.menu.goTo.allowing", rule)
    override fun goToProhibitingRule(rule: String) = message("gutter.menu.goTo.prohibiting", rule)
    override fun goToMismatchedRule(rule: String) = message("gutter.menu.goTo.mismatched", rule)
    override val goToAllowList get() = message("gutter.menu.goTo.allowList")
    override fun underRole(text: String, role: String) = message("gutter.menu.underRole", text, role)
    override fun missingSection(count: Int) = message("gutter.menu.section.missing", count.toString())
    override fun goToRule(rule: String) = message("gutter.menu.goTo.rule", rule)
    override fun declarationNotFound(reason: String) = message("gutter.menu.declarationNotFound", reason)
    override fun siteNotRecorded(text: String) = message("gutter.menu.siteNotRecorded", text)
    override fun roleSection(name: String) = message("gutter.menu.section.role", name)
    override val goToRole get() = message("gutter.menu.goTo.role")
    override fun openSibling(count: Int, stale: Boolean) = message(if (stale) "gutter.menu.siblings.stale" else "gutter.menu.siblings", count.toString())
    override fun moreSiblings(count: Int) = message("gutter.menu.siblings.more", count.toString())
    override val newFromTemplate get() = message("gutter.menu.newFromTemplate")
    override val projectSection get() = message("gutter.menu.section.project")
    override val checking get() = message("gutter.menu.checking")
    override fun runCheck(taskPath: String) = message("gutter.menu.runCheck", taskPath)
    override val reload get() = message("gutter.menu.reload")

    override val stalePrefix get() = message("gutter.stale.prefix")
    override fun rejected(by: String, declaration: String) =
        if (by.isEmpty()) message("gutter.hover.rejected", declaration) else message("gutter.hover.rejectedBy", by, declaration)
    override fun declaredAt(site: String) = message("gutter.hover.declaredAt", site)
}
