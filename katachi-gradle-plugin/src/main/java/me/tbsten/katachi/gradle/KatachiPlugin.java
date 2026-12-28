package me.tbsten.katachi.gradle;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;

import org.gradle.api.InvalidUserDataException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.SourceDirectorySet;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.testing.Test;
import org.gradle.jvm.toolchain.JavaLauncher;
import org.gradle.jvm.toolchain.JavaToolchainService;

/**
 * Registers one task per katachi processor on the module that holds the katachi architecture
 * definition.
 *
 * <p>A katachi definition lives in a test source set, so it can only be read by a JVM started
 * with that source set's runtime classpath. This plugin builds that JVM and nothing else: it
 * holds no knowledge of any individual processor, and it never starts a test runner.
 *
 * <p>Every processor key gets a {@link KatachiProcessorTask} named {@code katachi} followed by
 * the key with its first letter upper-cased. {@code docs}, {@code template}, {@code templates}
 * and {@code resolveRole} are registered by default, so {@code katachiDocs},
 * {@code katachiTemplate}, {@code katachiTemplates} and {@code katachiResolveRole} are always
 * there; a {@code register("layout", ...)} adds
 * {@code katachiLayout}. {@code katachiProcessors} runs
 * several of them in one JVM ({@link KatachiProcessorsTask}). An internal key such as
 * {@code internalTemplatesJson}, which the katachi IDE plugin runs, gets its task without a group
 * so that {@code ./gradlew tasks} does not offer it. A key whose task name is already
 * taken by another task stops the build at that {@code register(...)} line, rather than
 * replacing or shadowing the other task.
 *
 * <p>It also hands {@code -Dkatachi.baseline.update} and {@code -Dkatachi.baseline.prune} on to
 * every {@code Test} task of the module ({@link KatachiBaselineArguments}), so that the
 * architecture test can update its baseline.
 *
 * <p>With {@code katachi { report { sarif = true } }} every {@code Test} task also gets
 * {@code -Dkatachi.report.sarif} and {@code -Dkatachi.report.sourceRoots}
 * ({@link KatachiReportArguments}), and declares the SARIF file as an output.
 *
 * <p>Applying this plugin to a module without the {@code java} plugin (a Kotlin Multiplatform or
 * Android module) registers the tasks but leaves their classpath empty. Running one then fails,
 * before any JVM starts, with a message saying to apply the plugin to a {@code kotlin("jvm")}
 * module; configuring the build does not fail, so the module's other tasks still run.
 *
 * <h2>Example 1: apply it to the module that holds the definition</h2>
 *
 * <pre>{@code
 * // architecture-test/build.gradle.kts
 * plugins {
 *     kotlin("jvm")
 *     id("me.tbsten.katachi")
 * }
 * }</pre>
 *
 * <h2>Example 2: run it</h2>
 *
 * <pre>{@code
 * ./gradlew :architecture-test:katachiDocs
 * ./gradlew :architecture-test:tasks --group katachi
 * }</pre>
 *
 * @see KatachiProcessorTask
 */
public class KatachiPlugin implements Plugin<Project> {

    /** The task group every task of this plugin is reported under. */
    private static final String TASK_GROUP = "katachi";

    /**
     * The entry point every processor task starts, as the JVM names it.
     *
     * <p>{@code me/tbsten/katachi/processor/internal/Main.kt} of {@code me.tbsten.katachi:katachi}
     * compiles to this class. Nothing verifies the name at build time -- it is a string on
     * this side of the module boundary -- so a sample run is what catches a move.
     */
    private static final String KATACHI_MAIN_CLASS = "me.tbsten.katachi.processor.internal.MainKt";

    /** The name of the task that runs several processors in one JVM. */
    static final String PROCESSORS_TASK_NAME = "katachiProcessors";

    /** The name of the code generation task this plugin registers. */
    private static final String GENERATE_KATACHI_ENTRY_POINT_TASK_NAME = "generateKatachiEntryPoint";

    /** {@inheritDoc} */
    @Override
    public void apply(Project project) {
        // Read once, at configuration time, and carried as a plain File so that the task
        // holds no reference to the Project.
        final File projectDirectory = project.getLayout().getProjectDirectory().getAsFile();

        final KatachiExtension extension = project.getExtensions().create("katachi", KatachiExtension.class);

        // Filled in once the java plugin is there; empty before that and without it.
        final ConfigurableFileCollection testSourceRoots = project.files();

        // Wrapped in `project.provider { ... }` because `katachi { }` is evaluated after this
        // `apply(Project)` returns: reading `extension.getArchitecture()` right here would
        // always see the field's initial `null`, before the user's own build script had a
        // chance to call `setArchitecture(...)`.
        final TaskProvider<GenerateKatachiEntryPointTask> generateKatachiEntryPoint = project.getTasks()
                .register(GENERATE_KATACHI_ENTRY_POINT_TASK_NAME, GenerateKatachiEntryPointTask.class, task -> {
                    task.setGroup(TASK_GROUP);
                    task.setDescription(
                            "Writes the entry point every katachi processor task reads its "
                                    + "architecture and registered processors from.");
                    task.getArchitectureClassName().set(project.provider(extension::getArchitecture));
                    task.getProcessors().set(
                            project.provider(() -> extension.getProcessors().getRegistrations()));
                    task.getOutputDirectory().set(project.getLayout().getBuildDirectory()
                            .dir("generated/sources/katachi/test/kotlin"));
                });

        // Called right away for the default keys, and then from inside every `register(...)` the
        // build script makes -- so each task exists from the line that asked for it, without an
        // `afterEvaluate`, and is itself registered lazily.
        final KatachiProcessors processors = extension.getProcessors();

        // Registered before any processor key is seen, so a key whose task would be named the
        // same (`processors`) is refused by the check below with a message of its own.
        project.getTasks().register(PROCESSORS_TASK_NAME, KatachiProcessorsTask.class, task -> {
            task.setGroup(TASK_GROUP);
            task.setDescription(
                    "Runs several katachi processors in one JVM on the test runtime classpath of "
                            + "this module. Choose them with --processor <key> (repeatable); pass "
                            + "arguments to all of them with --arg key=value.");
            task.getMainClass().convention(KATACHI_MAIN_CLASS);
            task.setWorkingDir(projectDirectory);
            task.getArchitectureClassName().set(project.provider(extension::getArchitecture));
            task.getEntryPointClassName().convention(KatachiEntryPointSource.QUALIFIED_NAME);
            task.getRegisteredKeys().set(project.provider(
                    () -> new ArrayList<>(processors.getRegistrations().keySet())));
            task.getConfiguredArgs().set(project.provider(processors::getConfiguredArgs));
        });

        final Map<String, String> keyByTaskName = new HashMap<>();
        processors.whenKeyAdded(key -> {
            final String taskName = KatachiProcessors.taskNameOf(key);
            if (project.getTasks().getNames().contains(taskName)) {
                throw taskNameTaken(key, taskName, keyByTaskName.get(taskName));
            }
            keyByTaskName.put(taskName, key);
            project.getTasks().register(taskName, KatachiProcessorTask.class, task -> {
                // Read when the task is realized, after the build script has run, so a
                // `register("docs", ...)` replacing a default is what the description names.
                String internalDescription = processors.internalDescriptionOf(key);
                if (internalDescription == null) {
                    task.setGroup(TASK_GROUP);
                    final String purpose = processors.purposeOf(key);
                    task.setDescription(
                            "Runs the katachi processor " + processors.getRegistrations().get(key)
                                    + " (registered as \"" + key + "\") on the test runtime "
                                    + "classpath of this module. Pass arguments with --arg key=value."
                                    + (purpose == null ? "" : " " + purpose));
                } else {
                    // No group: `./gradlew tasks` leaves it out, and only `tasks --all` lists it.
                    task.setDescription(internalDescription);
                }
                task.getProcessorKey().set(key);
                // Read when the task is realized, like the description: only the default
                // `internalDefinitionJson` knows the option, and a re-registration replaces it.
                task.getDefinitionErrorsPath().set(project.provider(() -> processors.definitionErrorsPathOf(key)));
                // A convention, not a set: a build script's `withType<KatachiProcessorTask>()
                // .configureEach { mainClass.set(...) }` runs before this action for a task
                // registered after it, and must still win.
                task.getMainClass().convention(KATACHI_MAIN_CLASS);
                // JavaExec already resolves its working directory to the project directory.
                // Saying it here is what keeps the processor's output path (build/katachi/...)
                // from depending on a default nobody declared.
                task.setWorkingDir(projectDirectory);
                task.getArchitectureClassName().set(project.provider(extension::getArchitecture));
                task.getEntryPointClassName().convention(KatachiEntryPointSource.QUALIFIED_NAME);
                task.getConfiguredArgs().set(project.provider(() -> {
                    Map<String, String> forKey = processors.getConfiguredArgs().get(key);
                    return forKey == null ? Collections.<String, String>emptyMap() : forKey;
                }));
                // Read when the task is realized, like the description: an `outputs(...)` or a
                // `register("docs", ...)` written after this point still decides the answer.
                task.getReadsProjectFiles().set(project.provider(
                        () -> processors.resolvedOutputs(key).getReadsProjectFiles()));
                task.getDeclaredOutputDir().set(project.provider(() -> {
                    Object outputDir = processors.resolvedOutputs(key).getOutputDir();
                    return outputDir == null ? null : outputDir.toString();
                }));
                task.getOutputDirArg().set(project.provider(
                        () -> processors.resolvedOutputs(key).getOutputDirArg()));
                task.getWritesNothingWhen().set(project.provider(
                        () -> processors.resolvedOutputs(key).getWritesNothingWhen()));
                task.getWritesPartOfOutputDirWithArgs().set(project.provider(
                        () -> processors.resolvedOutputs(key).getWritesPartOfOutputDirWithArgs()));
            });
        });

        // `sourceSets` belongs to the java plugin, which `kotlin("jvm")` applies. Reading it
        // from inside `withPlugin` is what makes the order of the user's plugins { } block
        // irrelevant.
        project.getPluginManager().withPlugin("java", appliedPlugin -> {
            // `JavaPluginExtension.getSourceSets()` exists since Gradle 7.1 and is the
            // successor of `JavaPluginConvention`, which Gradle 9 removed along with
            // `Project.getConvention()`. This is the one spelling that compiles and runs on
            // both ends of the supported range.
            final JavaPluginExtension java = project.getExtensions().getByType(JavaPluginExtension.class);
            final SourceSet testSourceSet = java.getSourceSets().getByName(SourceSet.TEST_SOURCE_SET_NAME);

            // The Java directories, and the Kotlin ones when the Kotlin Gradle plugin registered
            // its `kotlin` extension on the source set -- found by name, because this module
            // never touches a Kotlin Gradle plugin type. Resolved lazily: the extension may be
            // added after this callback ran.
            testSourceRoots.from(testSourceSet.getJava().getSourceDirectories());
            testSourceRoots.from((Callable<Object>) () -> {
                Object kotlin = testSourceSet.getExtensions().findByName("kotlin");
                return kotlin instanceof SourceDirectorySet
                        ? ((SourceDirectorySet) kotlin).getSourceDirectories()
                        : Collections.emptyList();
            });

            // The generated file is Kotlin, added to the *Java* source directory set of the
            // `test` source set. That is not a mistake: the Kotlin Gradle plugin (confirmed in
            // 2.4.10's `KotlinJvmCompilationWireJavaSourcesSideEffect`, registered for every
            // `KotlinJvmCompilation` -- both `kotlin("jvm")` and a KMP `jvm { }` target) wires
            // `compilation.defaultSourceSet.kotlin.srcDirs(javaSourceSet.java.sourceDirectories)`,
            // and `sourceDirectories` is a *live* `FileCollection` -- a directory added to the
            // Java source set after that wiring ran is still picked up. Since this module is
            // Java only and never touches a Kotlin Gradle plugin type directly, this is the one
            // door available to hand Kotlin sources to `compileTestKotlin` at all.
            testSourceSet.getJava().srcDir(
                    generateKatachiEntryPoint.flatMap(GenerateKatachiEntryPointTask::getOutputDirectory));
            generateKatachiEntryPoint.configure(
                    task -> task.getTestRuntimeClasspath().from(testSourceSet.getRuntimeClasspath()));

            // Gradle 8 starts a JavaExec on the JVM running Gradle, which cannot load test classes
            // compiled for a newer toolchain; Gradle 9 already defaults to the toolchain. Set as a
            // convention below, so that a javaLauncher from the build script still wins.
            final Provider<JavaLauncher> toolchainLauncher = project.getExtensions()
                    .getByType(JavaToolchainService.class).launcherFor(java.getToolchain());

            // `configureEach` rather than a loop over what exists now: a processor registered
            // after this point still gets its classpath. `runtimeClasspath` carries the tasks
            // that produce it, and JavaExec declares `classpath` as @Classpath, so compiling the
            // tests is ordered before a run without a `dependsOn` of its own.
            project.getTasks().withType(KatachiProcessorTask.class).configureEach(task -> {
                task.setClasspath(testSourceSet.getRuntimeClasspath());
                task.getJavaLauncher().convention(toolchainLauncher);
                // A `katachi<Key>` task prints the same report `assert()` prints, so the same
                // `-Dkatachi.maxViolations` reaches its JVM. No `upToDateWhen`: the value only
                // changes what the report looks like, and as an @Input it reruns the task when
                // it changes, which is all that is needed.
                task.getJvmArgumentProviders().add(new KatachiMaxViolationsArguments(
                        project.getProviders().systemProperty(KatachiMaxViolationsArguments.MAX_VIOLATIONS_PROPERTY)));
                task.getJvmArgumentProviders().add(new KatachiProjectRootArguments(
                        project.getProviders().systemProperty(KatachiProjectRootArguments.PROJECT_ROOT_PROPERTY)));
            });
            project.getTasks().withType(KatachiProcessorsTask.class).configureEach(task -> {
                task.setClasspath(testSourceSet.getRuntimeClasspath());
                task.getJavaLauncher().convention(toolchainLauncher);
            });
        });

        // The architecture test is an ordinary Test task, and it is where the baseline is
        // updated. `-Dkatachi.baseline.update` on the Gradle command line reaches this build's
        // JVM only; this hands it on to every test JVM of the module. Every Test task rather
        // than `test` alone, because a project may keep its architecture test in a task of its
        // own.
        project.getTasks().withType(Test.class).configureEach(test -> {
            KatachiBaselineArguments baselineArguments = new KatachiBaselineArguments(
                    project.getProviders().systemProperty(KatachiBaselineArguments.UPDATE_PROPERTY),
                    project.getProviders().systemProperty(KatachiBaselineArguments.PRUNE_PROPERTY));
            test.getJvmArgumentProviders().add(baselineArguments);
            // An update or a prune is asked for to have its side effect on the baseline file,
            // which is not an output of the task. An unchanged input would otherwise report the
            // task UP-TO-DATE, or restore it FROM-CACHE, without having touched the file.
            test.getOutputs().upToDateWhen(baselineArguments.notRequested());
            test.getOutputs().doNotCacheIf(
                    "-Dkatachi.baseline.update or -Dkatachi.baseline.prune was given", baselineArguments.requested());
            // `-Dkatachi.maxViolations` the same way, minus the `upToDateWhen`: it changes what
            // the report looks like, not what is written, so being an @Input is enough.
            test.getJvmArgumentProviders().add(new KatachiMaxViolationsArguments(
                    project.getProviders().systemProperty(KatachiMaxViolationsArguments.MAX_VIOLATIONS_PROPERTY)));
            // `-Dkatachi.projectRoot` names the tree to check, so it is an @Input and a change
            // reruns the test instead of reporting the last tree's result.
            test.getJvmArgumentProviders().add(new KatachiProjectRootArguments(
                    project.getProviders().systemProperty(KatachiProjectRootArguments.PROJECT_ROOT_PROPERTY)));

            // `katachi { report { sarif = true } }`. `test` writes build/reports/katachi/
            // katachi.sarif; any other Test task writes under its own name, so two tasks of a
            // module never declare the same output.
            final String reportPath = "reports/katachi/"
                    + (SourceSet.TEST_SOURCE_SET_NAME.equals(test.getName()) ? "" : test.getName() + "/")
                    + "katachi.sarif";
            final Provider<File> sarifFile = project.getLayout().getBuildDirectory()
                    .file(reportPath).map(regularFile -> regularFile.getAsFile());
            final Provider<Boolean> sarif = project.provider(() -> extension.getReport().getSarif());
            test.getJvmArgumentProviders().add(new KatachiReportArguments(sarif, sarifFile, testSourceRoots));
            // Declared only while the report is on, so a build without it has the outputs it had.
            test.getOutputs().files((Callable<Object>) () ->
                    sarif.get() ? Collections.singletonList(sarifFile.get()) : Collections.emptyList());
            // The test JVM writes the file only when assert() runs; a run that skips it (a
            // --tests filter, a failure before it) must not leave the previous run's report
            // for upload-sarif to pick up as this run's.
            test.doFirst(new DeleteStaleSarifReports(sarif, sarifFile));
        });

        // A safety net alongside the `srcDir(...)` above. Whether `SourceDirectorySet`'s
        // `builtBy` reliably propagates to the Kotlin compile task has varied across Gradle
        // versions in the past; declaring the dependency explicitly here costs nothing when it
        // was already implied, and is the only thing standing between a stale generated file and
        // a green `compileTestKotlin` when it was not. Matched by name rather than by type
        // because this module never depends on the Kotlin Gradle plugin.
        project.getTasks().matching(t -> "compileTestKotlin".equals(t.getName()))
                .configureEach(t -> t.dependsOn(generateKatachiEntryPoint));
    }

    /**
     * The error for a processor key whose task name another task already holds.
     *
     * @param otherKey the processor key that registered the task first, or {@code null} when the
     *     task is not one of this plugin's.
     */
    private static InvalidUserDataException taskNameTaken(String key, String taskName, String otherKey) {
        String holder = otherKey == null
                ? (PROCESSORS_TASK_NAME.equals(taskName)
                        ? "\"" + taskName + "\" is the plugin's own task that runs several processors in one JVM"
                        : "this project already has a task named \"" + taskName + "\"")
                : "the katachi processor key \"" + otherKey + "\" already registered the task \""
                        + taskName + "\"";
        return new InvalidUserDataException(
                "katachi processor key \"" + key + "\" would register the task \"" + taskName
                        + "\", but " + holder + ". Each processor runs as katachi<Key>, and a task "
                        + "name cannot be shared, so nothing was replaced. Register the processor "
                        + "under a different key in katachi { processors { register(\"<key>\", ...) } }, "
                        + "e.g. \"" + key + "Check\", which registers \""
                        + KatachiProcessors.taskNameOf(key + "Check") + "\".");
    }
}
