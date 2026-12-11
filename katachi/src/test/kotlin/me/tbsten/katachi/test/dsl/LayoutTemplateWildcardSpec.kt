package me.tbsten.katachi.test.dsl

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.string.shouldContain
import me.tbsten.katachi.dsl.KatachiTemplateOnWildcardException
import me.tbsten.katachi.dsl.LayoutEntryKind
import me.tbsten.katachi.dsl.architecture
import me.tbsten.katachi.dsl.internal.Template
import me.tbsten.katachi.dsl.internal.flattenLayout
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.template

/** Wildcards without a name, and declaration mistakes found when flattening. */
class LayoutTemplateWildcardSpec : FreeSpec({
    "名前の無いワイルドカード" - {
        "名前の無い * を含むパスへの .template は KatachiTemplateOnWildcardException" {
            val thrown = shouldThrow<KatachiTemplateOnWildcardException> {
                layoutOf { "dir" / "*Repository".ktFile().template { "" } }
            }

            thrown.path shouldContain "*Repository.kt"
        }

        "capture() で名前を付ければ通る" {
            val entries = layoutOf { "dir" / "${capture("name")}Repository".ktFile().template { "" } }
            entries.single { it.kind == LayoutEntryKind.File }[Template].shouldNotBeNull()
        }

        "名前の無いディレクトリの * の下の .template も KatachiTemplateOnWildcardException" {
            shouldThrow<KatachiTemplateOnWildcardException> {
                layoutOf { "feature/*" { "A".file().template { "" } } }
            }
        }

        "エスケープしたリテラルの \\* は名前の無いワイルドカードに数えない" {
            // レビューで見つかったバグの再現: hasOwnUnnamedWildcard は segment 中の '*' を
            // そのまま数えていたので、captureSegment を持たないリテラルの \\* も1つと数え、
            // 名前の無いワイルドカードが残っていると誤って判定していた。
            val entries = layoutOf { "dir" / "Foo\\*.kt".file().template { "" } }
            entries.single { it.path == "dir/Foo\\*.kt" }[Template].shouldNotBeNull()
        }
    }

    "宣言の誤りは平坦化（assert() が最初に読む段）で見つかる" - {
        "flattenLayout() を呼んだだけで例外になる -- assert() はこれと同じ evaluateLayout を先に読む" {
            shouldThrow<KatachiTemplateOnWildcardException> {
                architecture {
                    "group".group {
                        "Role".role { layout { "*Repository".ktFile().template { "" } } }
                    }
                }.flattenLayout()
            }
        }
    }
})
