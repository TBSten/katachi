package me.tbsten.katachi.test.architecture.docs.docsite

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.site() = "Site".role {
    title = "ドキュメントサイト"
    summary = "Astro (Starlight) のサイト。中の構成は Astro の規約が決めるので katachi は言わない"
    example("astro.config.mjs", "Starlight とテーマの配線")
    example("package.json", "サイトの依存とスクリプト")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.Docs)
    layout {
        "docs" {
            // Toolchain config files land here and come and go.
            anyFile()
            // Astro owns what is inside this, down to the file names of the routes. `public` belongs to `Dokka`.
            "src".ignore()
            // `pnpm patch` writes the patched dependencies here, named by pnpm (`<name>@<version>.patch`).
            "patches" { "*.patch".file() }
        }
    }
}
