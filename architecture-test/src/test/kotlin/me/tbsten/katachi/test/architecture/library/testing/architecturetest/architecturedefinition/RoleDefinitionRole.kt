package me.tbsten.katachi.test.architecture.library.testing.architecturetest.architecturedefinition

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.konsist.declarations.KtFileContentScope
import me.tbsten.katachi.konsist.katachi.katachiDefinition
import me.tbsten.katachi.test.architecture.ARCHITECTURE_TEST_ROOT_PACKAGE

// The layout and the rules of the file are katachi-konsist's recommended ones, which already keep
// the role function free of modifiers such as `inline`. Only the import rule below is this repository's own.
fun DeclarationContainerScope.roleDefinition() =
    katachiDefinition.role(ARCHITECTURE_TEST_ROOT_PACKAGE, name = "RoleDefinition", diffWeight = null, content = noRoleOfAnotherGroup) {
        title = "役割の定義"
        summary = "役割1つを宣言する拡張関数と、その役割だけが使う private な部品を持つ <Name>Role.kt。呼ぶ group のディレクトリに置く"
        example("library/core/api/DslRole.kt", "Dsl の役割と、その制約を組み立てる private な関数")
    }

// What several roles share sits next to the entry; the Konsist rules in `konsist` are shared by every layer's role; a role of another group is not one of those.
private val noRoleOfAnotherGroup: KtFileContentScope.() -> Unit = {
    not.`import`("me.tbsten.katachi.test.architecture.*.*.**")
        .except("me.tbsten.katachi.test.architecture.konsist.*")
}
