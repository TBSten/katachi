package com.example.architecture

import me.tbsten.katachi.check.assert
import kotlin.test.Test

class ProjectArchitectureTest {
    @Test
    fun `the project structure matches the definition`() {
        projectArchitecture.assert()
    }
}
