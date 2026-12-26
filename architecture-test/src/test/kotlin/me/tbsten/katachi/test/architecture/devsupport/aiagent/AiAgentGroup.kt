package me.tbsten.katachi.test.architecture.devsupport.aiagent

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.processor.reviewlevel.ReviewLevel
import me.tbsten.katachi.test.architecture.processor.reviewlevel.reviewLevel

fun DeclarationContainerScope.aiAgentGroup() = "AiAgent".group {
    title = "AI エージェント"
    reviewLevel = ReviewLevel.Skip

    agentRule()
    agentSkill()
    agentSkillSymLink()
}
