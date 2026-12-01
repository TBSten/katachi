package me.tbsten.katachi.test.architecture.devsupport.aiagent

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.aiAgentGroup() = "AiAgent".group {
    title = "AI エージェント"

    agentRule()
    agentSkill()
    agentSkillSymLink()
}
