package me.tbsten.katachi.test.architecture.library.testing.architecturetest.architecturedefinition

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.konsist.katachi.katachiDefinition
import me.tbsten.katachi.test.architecture.ARCHITECTURE_TEST_ROOT_PACKAGE

// The layout and the rules of the file are katachi-konsist's recommended ones. A role written here
// instead of in its own `<Name>Role.kt` fails twice: DeclarationSiteSpec sees the wrong file name,
// and the recommended rules see a second function.
fun DeclarationContainerScope.groupDefinition() =
    katachiDefinition.group(ARCHITECTURE_TEST_ROOT_PACKAGE, name = "GroupDefinition", diffWeight = null) {
        title = "group の定義"
        summary = "group 1つを宣言する拡張関数だけを持つ <Name>Group.kt。group の名前のディレクトリに置く"
        example("library/LibraryGroup.kt", "Library の group と、その子の group")
    }
