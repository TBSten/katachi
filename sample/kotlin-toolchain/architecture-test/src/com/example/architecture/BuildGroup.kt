package com.example.architecture

import me.tbsten.katachi.ExperimentalKatachiApi
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.documented
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.toolchain.kotlinToolchain

@OptIn(ExperimentalKatachiApi::class)
fun DeclarationContainerScope.buildGroup() = kotlinToolchain {
    // The katachi plugin is a local plugin: the Kotlin Toolchain has no way to publish one yet,
    // so its sources are part of the project that uses it.
    "KatachiPlugin".role {
        summary = "The sources of the katachi plugin, which adds the `katachi<Key>` commands"
        documented = false
        layout {
            "katachi-plugin/src/me/tbsten/katachi/toolchain" / "*".ktFile()
            "katachi-plugin/test/me/tbsten/katachi/toolchain" / "*Test".ktFile()
        }
    }
    "Git".role {
        summary = "What is not handed to git"
        documented = false
        layout { ".gitignore".file() }
    }
    "Readme".role {
        summary = "How to run this sample"
        documented = false
        layout { "README.md".file() }
    }
}
