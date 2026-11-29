package me.tbsten.katachi.test.architecture.library.testing

import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.gradle.kotlin
import me.tbsten.katachi.dsl.gradle.sourceSet
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.benchmarks() = "Benchmarks".role {
    title = "性能ベンチマーク"
    summary = "JMH で walk・ロール照合・layout 評価・Konsist 解析・ktFileContent・Konture・初回の assert() を測る、公開しないモジュール。実プロジェクトでの計測と gradle-profiler のシナリオも置く"
    example("WalkBench.kt", "ファイル数 × ロール数 × モジュール数を振って、メモリ上の木で検査全体を測る")
    example("util/ProjectFixtures.kt", "ベンチマークが共有する準備（プロジェクトの生成と書き出し、測る前の確かめ）")
    scopeOfImpactComponents += listOf(ScopeOfImpactComponent.CiAndDevSupport)
    layout {
        "benchmark" {
            description = "JMH のベンチマークと、実プロジェクトでの計測。どちらも check には入らない"
            // Which component each benchmark watches, and why the others have none. Kept in step
            // with labels.json and the benchmarks by .github/scripts/check-benchmark-coverage.py.
            "README.md".file()
            "jmh".sourceSet / kotlin / "me/tbsten/katachi/benchmark" {
                "*Bench".ktFile()
                "util" {
                    description = "ベンチマークが共有する準備と定義の組み立て。計測そのものは置かない"
                    "*".ktFile()
                }
            }
            // Measures validate() on a real project cloned by the bench-real-project job: the runner,
            // and one coarse definition per project it knows.
            "realProject".sourceSet / kotlin / "me/tbsten/katachi/benchmark/realproject" {
                "RealProjectMain".ktFile()
                "*Architecture".ktFile()
            }
            // gradle-profiler's scenarios for the Gradle side, run against sample/jvm.
            "gradle-profiler" / "*.scenarios".file()
        }
    }
}
