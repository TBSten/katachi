package me.tbsten.katachi.test.architecture.devsupport.aiagent

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.agentRule() = "AgentRule".role {
    title = "エージェント設定"
    summary = "Claude Code が読むルール"
    example("CLAUDE.md", "リポジトリ全体に効く、エージェントへの指示")
    example("rules/kotlin.md", "docs/internal/kotlin/ の規約を読ませる入口")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        // What Claude Code reads first, at the repository root (docs/ keeps its own, as docs/CLAUDE.md).
        "CLAUDE.md".file()
        ".claude" {
            "rules" / "*.md".file()
        }
    }
}
