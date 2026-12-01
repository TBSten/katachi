package me.tbsten.katachi.test.architecture.devsupport.aiagent

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.agentSkillSymLink() = "AgentSkillSymLink".role {
    title = "エージェントのスキルへの symlink"
    summary = "利用者に配る skills/ のスキルを、katachi 自身の開発でも使えるようにする symlink"
    example(".claude/skills/katachi", "skills/katachi への symlink（中身は skills/ 側で AgentSkill として検査する）")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        // katachi does not follow a link, so it counts as one plain file here.
        ".claude" {
            "skills" / "katachi".file()
        }
    }
}
