package me.tbsten.katachi.test.architecture.library.integrations

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.LayoutScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.kotlin.ktFile
import me.tbsten.katachi.dsl.kotlin.ktsFile
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title
import me.tbsten.katachi.konsist.konsist
import me.tbsten.katachi.test.architecture.architectureutil.ScopeOfImpactComponent
import me.tbsten.katachi.test.architecture.architectureutil.plus
import me.tbsten.katachi.test.architecture.architectureutil.scopeOfImpactComponents

fun DeclarationContainerScope.idePluginModule() = "IdePlugin".role {
    title = "IDE プラグイン (katachi-intellij-plugin)"
    summary = "IntelliJ IDEA / Android Studio のプラグイン。実装・テスト・ビルド・プレビューとその日本語フォントまで"
    description = """
        `src/main/kotlin` は IDE の SDK に触る側（ツールウィンドウの登録、ガター、通知、設定）です。
        `src/shared/kotlin` はプラットフォーム非依存の側（モデル、データ層、ViewModel と UI 状態、Compose (Jewel) の画面）で、
        plugin 本体（IDE 同梱の Jewel）と headless preview（standalone Jewel）と uiTest の全部でコンパイルします。
        そのため preview は、出荷されるコードそのものを描きます。
        preview と uiTest は `src/shared` を直接読まず、Gradle の sync タスクが build/generated に書く写しを読みます
        （IntelliJ は 1 つのディレクトリを 1 つのモジュールにしか置けないため）。
    """.trimIndent()
    example("KatachiToolWindowFactory.kt", "Tool Window に Compose の画面を載せる")
    example("KatachiToolWindowContent.kt", "Tool Window の画面。preview と共有する")
    example("katachi-intellij-plugin/build.gradle.kts", "IntelliJ Platform Gradle Plugin の配線と、preview のタスク")
    example("katachi-intellij-plugin/gradle/libs.versions.toml", "対象の IDE（build 261）に揃えた版の塊")
    example("KatachiToolWindowRegistrationTest.kt", "plugin.xml に Tool Window が登録されていることを確かめる")
    example("AnalysisTestBase.kt", "プラットフォームのテストの土台")
    example("PreviewMain.kt", "シナリオとテーマごとに PNG を焼き、base のコミットで焼いたものと比べる")
    example("NotoSansJP-Regular.ttf", "build_font.sh が切り詰め、行の高さを Inter に合わせたもの")
    example("build_font.sh", "文字を集めてからフォントを作り直す入口")
    // パッケージは影響コンポーネントの 8 個に分かれていない（ガターと定義が互いを使う）ので、Role は 1 つのまま全部を挙げる
    scopeOfImpactComponents += listOf(
        ScopeOfImpactComponent.IdePluginTemplateGeneration,
        ScopeOfImpactComponent.IdePluginEditorGutter,
        ScopeOfImpactComponent.IdePluginEditorViolation,
        ScopeOfImpactComponent.IdePluginEditorNotification,
        ScopeOfImpactComponent.IdePluginEditorDefinition,
        ScopeOfImpactComponent.IdePluginScript,
        ScopeOfImpactComponent.IdePluginMcp,
        ScopeOfImpactComponent.IdePluginCommon,
    )
    layout {
        "katachi-intellij-plugin" / "src" {
            "main" / "kotlin" / "me/tbsten/katachi/intellij" {
                sdkCallsAreGuarded()
                "**" / "*".ktFile()
            }
            "main" / "resources" / "META-INF" / "plugin.xml".file()
            // The MCP tools, read only where the JetBrains MCP Server is present (`<depends optional="true">`).
            "main" / "resources" / "META-INF" / "katachi-mcp.xml".file()
            // The live templates registered with <defaultLiveTemplates> in plugin.xml.
            "main" / "resources" / "liveTemplates" / "katachi.xml".file()
            "main" / "resources" / "META-INF" / "pluginIcon.svg".file()
            "main" / "resources" / "META-INF" / "pluginIcon_dark.svg".file()
            "main" / "resources" / "icons" / "*.svg".file()
            // The 12×12 icons of the source files' gutter (ide-gutter), apart from the tool window's 13×13 ones.
            "main" / "resources" / "icons" / "gutter" / "*.svg".file()
            "main" / "resources" / "messages" / "KatachiBundle.properties".file()
            "main" / "resources" / "messages" / "KatachiBundle_*.properties".file()
            "shared" / "kotlin" / "me/tbsten/katachi/intellij" / "**" / "*".ktFile()
        }

        "katachi-intellij-plugin" {
            "build.gradle".ktsFile()
            "settings.gradle".ktsFile()
            "gradle.properties".file()
            "verifyPlugin-ignored-problems.txt".file()
            "verifyPlugin-allowed-deprecated-usages.txt".file()
            // Which screens are seen as a picture (preview or smoke) and which are not (prerelease 10-6).
            "SCREENS.md".file()
            // The pictures kept for the documentation, retaken at each release (prerelease 10-7).
            // The pictures themselves ("screenshots" / "*.png".file()) are added with the first pictures:
            // a wildcard that matches no file fails RoleCoverageSpec.
            "screenshots" / "README.md".file()
            "gradlew".file()
            "gradlew.bat".file()
            "gradle" {
                "libs.versions.toml".file()
                "wrapper" / "gradle-wrapper.jar".file()
                "wrapper" / "gradle-wrapper.properties".file()
            }
        }
        "katachi-intellij-plugin" / "src" / "test" {
            "kotlin" / "me/tbsten/katachi/intellij" / "**" {
                "*Test".ktFile()
                "*TestBase".ktFile()
                // What the tests share within a folder: their world, fixtures, and helpers.
                "*Support".ktFile()
                "*Fixtures".ktFile()
                "DiskGradleRunner".ktFile()
                // The waits for the real refresher's draw, shared by the gutter tests.
                "RefresherWaits".ktFile()
            }
            // The contract goldens: katachi's JSON and `katachiTemplate` outputs the parsers read.
            "resources" / "contract" / "json" / "*.json".file()
            "resources" / "contract" / "output" / "*.log".file()
            "resources" / "contract" / "output" / "*.exit".file()
            // The definition JSON and the glob cases: generated by katachi's own specs, or written by hand.
            "resources" / "contract" / "definition" / "*.json".file()
            "resources" / "contract" / "glob" / "*.json".file()
            // The goldens of the definition-authoring features: what the definition-errors JSON and the wildcard / duplicate / typo cases read.
            "resources" / "contract" / "authoring" / "*.json".file()
            // The gutter's text goldens (one per sample), and the copies of the samples' own files they are read from.
            "resources" / "contract" / "gutter" / "*.txt".file()
            "resources" / "contract" / "gutter" / "sources" / "**" / "*".file()
            // The MCP tools' golden: their names and input / output schemas as the MCP Server lists them.
            "resources" / "contract" / "mcp" / "*.txt".file()
        }
        // Fakes of the ports and builders of test data, shared by `test` and `uiTest` (which compiles a copy of them:
        // IntelliJ puts a directory in one module only, so uiTest cannot list src/test/kotlin/…/testing as its own).
        "katachi-intellij-plugin" / "src" / "sharedTest" / "kotlin" / "me/tbsten/katachi/intellij" / "testing" / "*".ktFile()
        // The Driver smoke: a real IDE started by Starter (JUnit 5), run on demand by `integrationTest`,
        // with what the tests share (how the repository is copied for the IDE to open, ...).
        "katachi-intellij-plugin" / "src" / "integrationTest" / "kotlin" / "me/tbsten/katachi/intellij" / "**" / "*".ktFile()
        // The property-based tests and the UI tests on standalone Compose, run by `uiTest` (which
        // `test` runs too), with what they build on: generators, operations, invariants, the renderer.
        "katachi-intellij-plugin" / "src" / "uiTest" / "kotlin" / "me/tbsten/katachi/intellij/uitest" / "**" / "*".ktFile()
        "katachi-intellij-plugin" / "src" / "preview" / "kotlin" / "me/tbsten/katachi/intellij/preview" / "*".ktFile()
        "katachi-intellij-plugin" / "src" / "preview" / "resources" / "fonts" / "noto-sans-jp" {
            "NotoSansJP-*.ttf".file()
            "OFL.txt".file()
        }
        "katachi-intellij-plugin" / "scripts" / "preview-font" {
            "*.py".file()
            "*.sh".file()
            // The characters collect_chars.py found, kept so a rebuild gives the same bytes.
            "chars.txt".file()
        }
    }
}

private fun LayoutScope.sdkCallsAreGuarded() =
    "IntelliJ SDK を呼ぶファイルは sdkCall で囲うこと".konsist {
        files.mustNot(::callsSdkUnguarded)
    }

private val FILES_WITHOUT_SDK_CALLS: Map<String, String> = mapOf(
    "SdkCalls" to "defines sdkCall",
    "KatachiBundle" to "lookups of the plugin's own keys; a missing key shows as !key!, it does not throw",
    "KatachiSettings" to "persisted state; every caller calls getInstance() inside sdkCall",
    "KatachiDebugBridge" to "driven by the Driver smoke only, where an exception is meant to reach the test",
    "EntryGenerationSupport" to "packageOfDirectory is called only inside sdkCall { readAction { } } (IdeEffectsImpl); the rest is text",
    "KatachiNotificationPanel" to "builds Swing components; its only caller wraps the build in sdkCall (KatachiEditorNotificationProvider)",
    "KatachiToolWindowViewModel" to "calls nothing of the SDK but its Logger",
    "DefinitionModelService" to "an interface: types and signatures, no SDK call; the implementation wraps its calls in sdkCall",
    "ResolvedSite" to "a result type that holds a VirtualFile; no SDK call; the implementation that finds it wraps its calls in sdkCall",
    "ViolationsService" to "an interface: types and signatures, no SDK call; the implementation wraps its calls in sdkCall",
    "GutterActions" to "runs the foundation's actions; its callers (the gutter menu's row, the quick fix) call it inside sdkCall",
    "AnnotationRanges" to "reads the PSI's declarations and the Document; its only caller (the violation annotator's doAnnotate) wraps the call in sdkCall",
    "ViolationAnnotation" to "types that hold a PsiFile, a VirtualFile and a TextRange; no SDK call",
    "KatachiDeclarationLineMarkerProvider" to "hands the daemon's elements to GutterMarkerDrawing, which wraps every SDK call in sdkCall",
    "KatachiFileLineMarkerProvider" to "hands the daemon's elements to GutterMarkerDrawing, which wraps every SDK call in sdkCall",
    "NoRoleDecider" to "reads through RulesPorts and the definition service, whose implementations wrap their SDK calls in sdkCall; both callers, the two providers (NoRoleNotificationProvider and KatachiEditorNotificationProvider), wrap the whole decision in sdkCall",
    "NoRoleNotificationPanel" to "builds Swing components; its only caller wraps the build in sdkCall (NoRoleNotificationProvider)",
    "AnchorShapes" to "reads the shape of a call from the PSI alone (no resolve, no index); its only caller, DefinitionAnchors, wraps the call in sdkCall",
    "AuthoringPorts" to "a project service holding a lambda that finds the definition service; the features that call it (completion, debug reader) wrap their use in sdkCall",
    "DefinitionErrorAnnotation" to "types that hold a PsiFile, a VirtualFile and a TextRange; no SDK call",
    "KatachiCodeVisionGroup" to "returns constant strings for the settings page; no SDK call",
    "NoRolePanels" to "a weak map of editors to panels; no SDK call, only SDK types as keys",
    "KatachiScriptRunConfiguration" to "the Run framework's own callbacks: an ExecutionException (no CLI, no script) must reach the framework, which shows it in the Run tool window, so sdkCall would swallow it; the one SDK lookup that is not an exception, KatachiCliEnvironment, wraps its calls in sdkCall",
    "KatachiDraftSource" to "reads the definition service and the role's files for the live template macros; its only callers, the katachiDraft*() macros of KatachiDraftMacros, wrap the call in sdkCall",
    "KatachiMcpTools" to "uses Project only as the type its factory takes; the VFS lookup lives in McpArguments, inside sdkCall",
    "KatachiPorts" to "holds the service's ports; its factory only constructs them from a Project, no SDK call",
    "DefinitionReload" to "hops to Dispatchers.EDT to start a reload; the service's own calls wrap their SDK use in sdkCall",
    "KatachiMcpToolset" to "the MCP Server's entry: its `call` catches every failure of the tools itself and turns it into mcpFail (which must reach the server, so sdkCall would swallow it); the SDK calls behind it are in KatachiMcpTools' collaborators, inside sdkCall",
)

private fun callsSdkUnguarded(file: KoFileDeclaration): Boolean =
    file.name !in FILES_WITHOUT_SDK_CALLS &&
        file.imports.any { it.name.startsWith("com.intellij.") } &&
        "sdkCall" !in file.text
