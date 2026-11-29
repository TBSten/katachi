package me.tbsten.katachi.intellij.presentation.rules

abstract class NoRoleDecisionTableTestBase {
    internal fun noRole(input: NoRoleInput): NoRoleDecision.NoRole =
        decideNoRoleNotification(input) as? NoRoleDecision.NoRole ?: throw AssertionError("expected NoRole but was ${decideNoRoleNotification(input)}")
}
