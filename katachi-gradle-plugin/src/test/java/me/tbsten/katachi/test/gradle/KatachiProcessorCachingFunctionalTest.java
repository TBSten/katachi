package me.tbsten.katachi.test.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.BuildTask;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Which processor tasks Gradle may skip or restore from the build cache, and which it must run
 * every time.
 *
 * <p>A processor task is only skippable when it declared that it reads no project file and
 * said where it writes. Everything else -- a processor that walks the project, one that
 * declared nothing, a documentation run in {@code mode=check} that writes nothing -- has to
 * keep running every time, because Gradle has no input that would tell it the project changed.
 * An up-to-date answer there would be a check passing on files it never looked at.
 *
 * <p>The fixture's entry point imitates the documentation processor: it writes one page to the
 * directory {@code --arg=outputDir=} names, {@code build/katachi/docs} otherwise, and writes
 * nothing under {@code --arg=mode=check}. Like the real one, the page names the first file of
 * {@code app/usecase} as its example when that directory exists. katachi's own {@code docs} is
 * declared as reading the project for that reason, so the tests of skipping and caching it
 * declare it back with {@link #DOCS_DECLARED_NOT_TO_READ}, as a definition that names its
 * examples may.
 */
class KatachiProcessorCachingFunctionalTest {

    private static final String PLUGIN_ID = "me.tbsten.katachi";

    /** Where the fixture's entry point writes when no {@code outputDir} is given. */
    private static final String DEFAULT_PAGE = "build/katachi/docs/index.md";

    /** The one line that lets {@code katachiDocs} be skipped and cached again. */
    private static final String DOCS_DECLARED_NOT_TO_READ =
            "outputs(\"docs\") {\n"
                    + "    readsProjectFiles = false\n"
                    + "}\n";

    static Stream<String> gradleVersions() {
        return KatachiPluginFunctionalTest.gradleVersions();
    }

    @ParameterizedTest(name = "Gradle {0}")
    @MethodSource("gradleVersions")
    @DisplayName("katachi の docs は、例に取ったプロジェクトのファイルの名前が変われば走り直して新しい名前を書く")
    void docsRunsAgainWhenTheFileItTookAsAnExampleChanges(String gradleVersion, @TempDir Path projectDir)
            throws IOException {
        writeFixture(projectDir, "");
        write(projectDir.resolve("app/usecase/GetUserUseCase.kt"), "class GetUserUseCase\n");
        run(projectDir, gradleVersion, ":katachiDocs");
        assertEquals("page of v1\nExample: GetUserUseCase.kt", read(projectDir.resolve(DEFAULT_PAGE)));

        Files.move(
                projectDir.resolve("app/usecase/GetUserUseCase.kt"),
                projectDir.resolve("app/usecase/FetchUserUseCase.kt"));

        // Nothing Gradle is told about changed: the classpath and the arguments are the same.
        // UP-TO-DATE here would leave a page naming a file that is gone.
        assertEquals(TaskOutcome.SUCCESS, outcome(run(projectDir, gradleVersion, ":katachiDocs"), ":katachiDocs"));
        assertEquals("page of v1\nExample: FetchUserUseCase.kt", read(projectDir.resolve(DEFAULT_PAGE)));
    }

    @ParameterizedTest(name = "Gradle {0}")
    @MethodSource("gradleVersions")
    @DisplayName("読まないと宣言し直した docs は2回目が UP-TO-DATE になり、出力を消すと build cache から戻る")
    void docsIsUpToDateAndRestoredFromTheCache(String gradleVersion, @TempDir Path projectDir)
            throws IOException {
        writeFixture(projectDir, DOCS_DECLARED_NOT_TO_READ);

        assertEquals(TaskOutcome.SUCCESS, outcome(run(projectDir, gradleVersion, ":katachiDocs"), ":katachiDocs"));
        assertEquals(
                TaskOutcome.UP_TO_DATE,
                outcome(run(projectDir, gradleVersion, ":katachiDocs"), ":katachiDocs"));

        deleteRecursively(projectDir.resolve("build/katachi/docs"));
        assertEquals(
                TaskOutcome.FROM_CACHE,
                outcome(run(projectDir, gradleVersion, ":katachiDocs"), ":katachiDocs"));
        assertEquals("page of v1", read(projectDir.resolve(DEFAULT_PAGE)));
    }

    @ParameterizedTest(name = "Gradle {0}")
    @MethodSource("gradleVersions")
    @DisplayName("読まないと宣言し直した docs も、定義（test のクラス）か --arg が変われば再実行される")
    void docsRunsAgainWhenAnInputChanges(String gradleVersion, @TempDir Path projectDir)
            throws IOException {
        writeFixture(projectDir, DOCS_DECLARED_NOT_TO_READ);
        run(projectDir, gradleVersion, ":katachiDocs");

        writeEntryPoint(projectDir, "v2");
        assertEquals(TaskOutcome.SUCCESS, outcome(run(projectDir, gradleVersion, ":katachiDocs"), ":katachiDocs"));
        assertEquals("page of v2", read(projectDir.resolve(DEFAULT_PAGE)));

        assertEquals(
                TaskOutcome.SUCCESS,
                outcome(run(projectDir, gradleVersion, ":katachiDocs", "--arg", "note=x"), ":katachiDocs"));
    }

    @ParameterizedTest(name = "Gradle {0}")
    @MethodSource("gradleVersions")
    @DisplayName("読まないと宣言し直した docs は、--arg outputDir= で出力先を変えると Gradle が見る出力もそこに移る")
    void theOutputFollowsTheOutputDirArg(String gradleVersion, @TempDir Path projectDir)
            throws IOException {
        writeFixture(projectDir, DOCS_DECLARED_NOT_TO_READ);
        String[] toElsewhere = {":katachiDocs", "--arg", "outputDir=build/elsewhere"};

        run(projectDir, gradleVersion, toElsewhere);
        assertTrue(Files.exists(projectDir.resolve("build/elsewhere/index.md")));
        assertEquals(
                TaskOutcome.UP_TO_DATE,
                outcome(run(projectDir, gradleVersion, toElsewhere), ":katachiDocs"));

        // Had Gradle been watching build/katachi/docs instead, this would still be UP-TO-DATE
        // and the page would stay missing. FROM-CACHE is as good as a run: the page is back.
        Files.delete(projectDir.resolve("build/elsewhere/index.md"));
        TaskOutcome third = outcome(run(projectDir, gradleVersion, toElsewhere), ":katachiDocs");
        assertTrue(
                third == TaskOutcome.SUCCESS || third == TaskOutcome.FROM_CACHE,
                "the deleted page was not noticed: " + third);
        assertEquals("page of v1", read(projectDir.resolve("build/elsewhere/index.md")));
    }

    @ParameterizedTest(name = "Gradle {0}")
    @MethodSource("gradleVersions")
    @DisplayName("読まないと宣言し直しても、mode=check の docs は何も書かないので毎回実行され、出力先も作られない")
    void docsInCheckModeRunsEveryTime(String gradleVersion, @TempDir Path projectDir) throws IOException {
        writeFixture(projectDir, DOCS_DECLARED_NOT_TO_READ);
        appendBuildScript(
                projectDir,
                "katachi { processors { docs { mode = me.tbsten.katachi.gradle.KatachiDocsMode.CHECK } } }\n");

        assertEquals(TaskOutcome.SUCCESS, outcome(run(projectDir, gradleVersion, ":katachiDocs"), ":katachiDocs"));
        assertEquals(TaskOutcome.SUCCESS, outcome(run(projectDir, gradleVersion, ":katachiDocs"), ":katachiDocs"));
        assertFalse(
                Files.exists(projectDir.resolve("build/katachi/docs")),
                "Gradle created the output directory of a run that writes nothing");
    }

    @ParameterizedTest(name = "Gradle {0}")
    @MethodSource("gradleVersions")
    @DisplayName("読まないと宣言し直しても、--arg mode=check も同じく毎回実行される")
    void docsWithTheCheckArgRunsEveryTime(String gradleVersion, @TempDir Path projectDir) throws IOException {
        writeFixture(projectDir, DOCS_DECLARED_NOT_TO_READ);

        run(projectDir, gradleVersion, ":katachiDocs", "--arg", "mode=check");
        assertEquals(
                TaskOutcome.SUCCESS,
                outcome(run(projectDir, gradleVersion, ":katachiDocs", "--arg", "mode=check"), ":katachiDocs"));
    }

    @ParameterizedTest(name = "Gradle {0}")
    @MethodSource("gradleVersions")
    @DisplayName("読まないと宣言し直しても、--arg only= の docs は毎回実行され、書かなかったページを build cache で消さない")
    void docsWithTheOnlyArgRunsEveryTimeAndKeepsTheOtherPages(String gradleVersion, @TempDir Path projectDir)
            throws IOException {
        writeFixture(projectDir, DOCS_DECLARED_NOT_TO_READ);
        String[] onlyScreen = {":katachiDocs", "--arg", "only=App.Screen"};

        run(projectDir, gradleVersion, onlyScreen);
        Path other = projectDir.resolve("build/katachi/docs/App/Other.md");
        write(other, "a page this run leaves alone");

        // Had the first run been cached, this one would be FROM-CACHE: Gradle empties the
        // directory before it restores one, and the other page would be gone.
        assertEquals(TaskOutcome.SUCCESS, outcome(run(projectDir, gradleVersion, onlyScreen), ":katachiDocs"));
        assertEquals("a page this run leaves alone", read(other));
    }

    @ParameterizedTest(name = "Gradle {0}")
    @MethodSource("gradleVersions")
    @DisplayName("何も宣言していない processor はこれまでどおり毎回実行される")
    void anUndeclaredProcessorRunsEveryTime(String gradleVersion, @TempDir Path projectDir)
            throws IOException {
        writeFixture(projectDir, "register(\"roleNames\", \"fixture.RoleNames\")\n");

        run(projectDir, gradleVersion, ":katachiRoleNames");
        assertEquals(
                TaskOutcome.SUCCESS,
                outcome(run(projectDir, gradleVersion, ":katachiRoleNames"), ":katachiRoleNames"));
    }

    @ParameterizedTest(name = "Gradle {0}")
    @MethodSource("gradleVersions")
    @DisplayName("walk しないと宣言し出力先を言った processor は UP-TO-DATE になる")
    void aDeclaredNonWalkingProcessorIsUpToDate(String gradleVersion, @TempDir Path projectDir)
            throws IOException {
        writeFixture(
                projectDir,
                "register(\"roleNames\", \"fixture.RoleNames\")\n"
                        + "outputs(\"roleNames\") {\n"
                        + "    readsProjectFiles = false\n"
                        + "    outputDir = \"build/katachi/docs\"\n"
                        + "}\n");

        run(projectDir, gradleVersion, ":katachiRoleNames");
        assertEquals(
                TaskOutcome.UP_TO_DATE,
                outcome(run(projectDir, gradleVersion, ":katachiRoleNames"), ":katachiRoleNames"));
    }

    @ParameterizedTest(name = "Gradle {0}")
    @MethodSource("gradleVersions")
    @DisplayName("walk すると宣言した processor は出力先を言っても毎回実行される")
    void aWalkingProcessorRunsEveryTime(String gradleVersion, @TempDir Path projectDir)
            throws IOException {
        writeFixture(
                projectDir,
                "register(\"layout\", \"me.tbsten.katachi.check.LayoutCheck\")\n"
                        + "outputs(\"layout\") {\n"
                        + "    readsProjectFiles = true\n"
                        + "    outputDir = \"build/katachi/docs\"\n"
                        + "}\n");

        run(projectDir, gradleVersion, ":katachiLayout");
        assertEquals(
                TaskOutcome.SUCCESS,
                outcome(run(projectDir, gradleVersion, ":katachiLayout"), ":katachiLayout"));
    }

    @ParameterizedTest(name = "Gradle {0}")
    @MethodSource("gradleVersions")
    @DisplayName("docs を自前の processor に差し替えると、katachi の docs の宣言は引き継がれない")
    void aReplacedDocsProcessorRunsEveryTime(String gradleVersion, @TempDir Path projectDir)
            throws IOException {
        writeFixture(projectDir, "register(\"docs\", \"fixture.OurOwnDocs\")\n");

        run(projectDir, gradleVersion, ":katachiDocs");
        assertEquals(
                TaskOutcome.SUCCESS,
                outcome(run(projectDir, gradleVersion, ":katachiDocs"), ":katachiDocs"));
    }

    /**
     * Writes a fixture project whose every processor task starts the fixture's own entry point.
     *
     * @param processors the body of {@code katachi { processors { } } }, or the empty string.
     */
    private static void writeFixture(Path projectDir, String processors) throws IOException {
        // A build cache of the fixture's own, so that a FROM-CACHE answer cannot come from an
        // entry some earlier test left in TestKit's shared Gradle user home.
        write(
                projectDir.resolve("settings.gradle.kts"),
                "rootProject.name = \"katachi-caching-fixture\"\n"
                        + "buildCache {\n"
                        + "    local {\n"
                        + "        directory = File(rootDir, \"build-cache\")\n"
                        + "    }\n"
                        + "}\n");
        write(
                projectDir.resolve("build.gradle.kts"),
                "import me.tbsten.katachi.gradle.KatachiProcessorTask\n"
                        + "\n"
                        + "plugins {\n"
                        + "    java\n"
                        + "    id(\"" + PLUGIN_ID + "\")\n"
                        + "}\n"
                        + "\n"
                        + "tasks.withType<KatachiProcessorTask>().configureEach {\n"
                        + "    mainClass.set(\"Docs\")\n"
                        + "}\n"
                        + "\n"
                        + "katachi {\n"
                        + "    architecture = \"fixture.ProjectArchitectureKt\"\n"
                        + "    processors {\n"
                        + processors
                        + "    }\n"
                        + "}\n");
        writeEntryPoint(projectDir, "v1");
    }

    /**
     * Writes the fixture's entry point, which stands in for the definition: changing
     * {@code version} is changing what the test source set compiles to.
     */
    private static void writeEntryPoint(Path projectDir, String version) throws IOException {
        write(
                projectDir.resolve("src/test/java/Docs.java"),
                "public final class Docs {\n"
                        + "    public static void main(String[] args) throws Exception {\n"
                        + "        String outputDir = \"build/katachi/docs\";\n"
                        + "        for (String arg : args) {\n"
                        + "            if (arg.equals(\"--arg=mode=check\")) return;\n"
                        + "            if (arg.startsWith(\"--arg=outputDir=\")) {\n"
                        + "                outputDir = arg.substring(\"--arg=outputDir=\".length());\n"
                        + "            }\n"
                        + "        }\n"
                        + "        String content = \"page of " + version + "\";\n"
                        + "        String[] examples = new java.io.File(\"app/usecase\").list();\n"
                        + "        if (examples != null && examples.length > 0) {\n"
                        + "            java.util.Arrays.sort(examples);\n"
                        + "            content += \"\\nExample: \" + examples[0];\n"
                        + "        }\n"
                        + "        java.io.File page = new java.io.File(outputDir, \"index.md\");\n"
                        + "        page.getParentFile().mkdirs();\n"
                        + "        java.nio.file.Files.write(page.toPath(), content.getBytes(\"UTF-8\"));\n"
                        + "    }\n"
                        + "}\n");
    }

    private static void appendBuildScript(Path projectDir, String text) throws IOException {
        Path buildScript = projectDir.resolve("build.gradle.kts");
        write(buildScript, read(buildScript) + "\n" + text);
    }

    private static BuildResult run(Path projectDir, String gradleVersion, String... arguments) {
        List<String> all = new ArrayList<>(Arrays.asList(arguments));
        all.add("--stacktrace");
        all.add("--configuration-cache");
        all.add("--build-cache");
        return GradleRunner.create()
                .withProjectDir(projectDir.toFile())
                .withGradleVersion(gradleVersion)
                .withPluginClasspath()
                .forwardOutput()
                .withArguments(all)
                .build();
    }

    private static TaskOutcome outcome(BuildResult result, String taskPath) {
        BuildTask task = result.task(taskPath);
        assertNotNull(task, taskPath + " never entered the task graph:\n" + result.getOutput());
        return task.getOutcome();
    }

    private static String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    private static void write(Path path, String content) throws IOException {
        Files.createDirectories(path.getParent());
        Files.write(path, content.getBytes(StandardCharsets.UTF_8));
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(path)) {
            walk.sorted((a, b) -> b.compareTo(a)).forEach(each -> each.toFile().delete());
        }
    }
}
