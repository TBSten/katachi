package me.tbsten.katachi.test.architecture.spec

import io.kotest.core.spec.style.FreeSpec
import me.tbsten.katachi.test.architecture.konsist.LayerDependency

class LayerDependencySpec : FreeSpec({
    "katachi の層は、後ろの層を import しない" {
        LayerDependency.konsistTest()
    }
})
