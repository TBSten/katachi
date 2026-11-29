package me.tbsten.katachi.test.check

import me.tbsten.katachi.dsl.Architecture
import me.tbsten.katachi.dsl.ArchitectureScope
import me.tbsten.katachi.dsl.gradle.gradle
import me.tbsten.katachi.dsl.kotlin.ktFile

private const val APP_SOURCES = "app/src/main/kotlin/com/example/sample"

private const val DOMAIN_SOURCES = "core/domain/src/main/kotlin/com/example/sample"

/**
 * The definition the design's worked cases are written against: a feature group written
 * with wildcards, two module-by-module places for tests, and `gradle()` for the synthetic
 * `build.gradle.kts` of every module.
 */
internal fun featureDefinition(more: ArchitectureScope.() -> Unit = {}): Architecture = architectureOf {
    "feature".group {
        "Screen".role { layout { "feature" / "*" / FEATURE_PACKAGE / "*" / "*Screen".ktFile() } }
        "ViewModel".role { layout { "feature" / "*" / FEATURE_PACKAGE / "*" / "*ViewModel".ktFile() } }
        "FeatureComponent".role { layout { "feature" / "*" / FEATURE_PACKAGE / "*" / "component" / "*".ktFile() } }
        "FeatureTest".role {
            layout {
                "feature/home/src/test/kotlin/com/example/sample/feature/home" / "*Test".ktFile()
                "feature/settings/src/test/kotlin/com/example/sample/feature/settings" / "*Test".ktFile()
            }
        }
    }
    "app".group {
        "DiModule".role { layout { "$APP_SOURCES/di/module" / "*Module".ktFile() } }
        "ActivityEntrypoint".role { layout { APP_SOURCES / "MainActivity".ktFile() } }
    }
    "domain".group {
        "UseCase".role { layout { "$DOMAIN_SOURCES/useCase" / "*UseCase".ktFile() } }
        "Repository".role { layout { "$DOMAIN_SOURCES/repository" / "*Repository".ktFile() } }
    }
    gradle()
    more()
}

private const val FEATURE_PACKAGE = "src/main/kotlin/com/example/sample/feature"
