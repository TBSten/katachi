package me.tbsten.katachi.gradle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import javax.inject.Inject;

import org.gradle.api.Action;
import org.gradle.api.InvalidUserDataException;
import org.gradle.api.model.ObjectFactory;

/**
 * The receiver of {@code katachi { processors { ... } } }: every processor this module
 * registers, keyed by the name its Gradle task is derived from.
 *
 * <p>Every key gets a task of its own, named {@code katachi} followed by the key with its first
 * letter upper-cased: {@code register("layout", ...)} adds {@code katachiLayout}. The task is
 * registered the moment {@link #register} is called, not in {@code afterEvaluate}, so it is
 * there for the configuration cache and for {@code ./gradlew tasks} alike.
 *
 * <p>Validation happens right here, inside {@link #register}, rather than being deferred to the
 * code generator. This is the only point in the whole path that still knows which line of the
 * user's {@code build.gradle.kts} a bad key or class name came from -- a mistake caught later
 * only points at the generated file's own compile error, with the user's own build script
 * nowhere in the stack trace. This module does not depend on {@code :katachi}, so every error
 * here is a plain Gradle exception rather than a Katachi one.
 *
 * <p>Gradle makes this object for {@link KatachiExtension}, and this object has Gradle make the
 * typed blocks it hands out, so that in a {@code build.gradle} (Groovy) the closure given to
 * {@link #docs(Action)}, {@link #register(String, String, Action)} and every other method taking
 * an {@link Action} -- {@code diff { markdown { } }} included -- runs against the block it
 * configures. {@link KatachiExtension} says why that takes Gradle.
 *
 * <h2>Which processors are there without being registered</h2>
 *
 * <p>{@code docs}, {@code template}, {@code templates} and {@code resolveRole} are registered for
 * every module this plugin is applied to, so {@code katachiDocs}, {@code katachiTemplate},
 * {@code katachiTemplates} and {@code katachiResolveRole} work with an empty
 * {@code katachi { } } block. So is
 * {@code internalTemplatesJson} and {@code internalDefinitionJson}, which the katachi IDE plugin
 * runs to read the templates and the whole definition as JSON; their tasks have no group, since
 * they are not meant to be run by hand. They are the only ones: the
 * checks ({@code LayoutCheck}, {@code FileConstraintCheck}) are not registered by default,
 * although {@code :katachi} carries them too. A check already runs where a build expects it to,
 * in the {@code test} task through {@code assert()}; a default {@code katachiLayout} would be a
 * second way to run the same check that nobody asked for, and a CI that runs both would report
 * every violation twice. A module that wants to run a check from the command line registers it,
 * as in the example below.
 *
 * <p>A {@link #register} of the same key wins. Without that, swapping in a documentation
 * processor of one's own would mean either accepting katachi's under its natural name or
 * inventing a second one, and the default would have taken a name away from the user rather
 * than saved them a line.
 *
 * <h2>Example 1: register two processors</h2>
 *
 * <pre>{@code
 * katachi {
 *     architecture = "com.example.projectArchitecture"
 *     processors {
 *         register("layout", "me.tbsten.katachi.check.LayoutCheck")
 *         register("fileConstraint", "me.tbsten.katachi.check.FileConstraintCheck")
 *     }
 * }
 * }</pre>
 *
 * <h2>Example 2: replace the built-in documentation processor</h2>
 *
 * <pre>{@code
 * katachi {
 *     architecture = "com.example.projectArchitecture"
 *     processors {
 *         register("docs", "com.example.processors.OurOwnDocs");
 *     }
 * }
 * }</pre>
 *
 * @see KatachiExtension
 */
public class KatachiProcessors {

    /**
     * The registrations every module gets without asking, key to fully qualified class name.
     *
     * <p>Only processors that live in {@code me.tbsten.katachi:katachi} itself may be listed
     * here. The generated entry point writes each of these into a {@code ::class.java} literal
     * that has to compile against the module's test compile classpath, so a class from an
     * artifact the module did not depend on would break {@code compileTestKotlin} for every user
     * of this plugin rather than only for the one who asked for it.
     */
    private static final Map<String, String> DEFAULT_REGISTRATIONS = defaultRegistrations();

    private static Map<String, String> defaultRegistrations() {
        Map<String, String> defaults = new LinkedHashMap<>();
        defaults.put("docs", "me.tbsten.katachi.docs.GenerateDocumentation");
        defaults.put("diff", "me.tbsten.katachi.diff.DiffReport");
        defaults.put("template", "me.tbsten.katachi.template.GenerateCodeFromTemplate");
        defaults.put("templates", "me.tbsten.katachi.template.DescribeTemplates");
        defaults.put("resolveRole", "me.tbsten.katachi.resolve.ResolveRole");
        defaults.put(INTERNAL_TEMPLATES_JSON_KEY, "me.tbsten.katachi.ide.internal.DescribeTemplatesJson");
        defaults.put(INTERNAL_DEFINITION_JSON_KEY, "me.tbsten.katachi.ide.internal.DescribeDefinition");
        return defaults;
    }

    /** The key the katachi IDE plugin runs, as {@code katachiInternalTemplatesJson}, to list the templates. */
    static final String INTERNAL_TEMPLATES_JSON_KEY = "internalTemplatesJson";

    /** Where {@code katachiInternalTemplatesJson} writes, relative to the module directory. */
    static final String INTERNAL_TEMPLATES_JSON_DIR = "build/katachi/internalTemplatesJson";

    /**
     * The key the katachi IDE plugin runs, as {@code katachiInternalDefinitionJson}, to read the
     * whole definition: roles, layout, constraints, the files each entry matched, and the templates.
     */
    static final String INTERNAL_DEFINITION_JSON_KEY = "internalDefinitionJson";

    /** Where {@code katachiInternalDefinitionJson} writes, relative to the module directory. */
    static final String INTERNAL_DEFINITION_JSON_DIR = "build/katachi/internalDefinitionJson";

    /**
     * Where {@code katachiInternalDefinitionJson} writes the mistakes of the definition, relative to
     * the module directory: next to {@code definition.json}. Passed to the processor's JVM as
     * {@code --definition-errors=}, an option for the IDE plugin only.
     */
    static final String INTERNAL_DEFINITION_ERRORS_PATH =
            INTERNAL_DEFINITION_JSON_DIR + "/definition-errors.json";

    /**
     * The arguments a default registration runs with, by key, while it still points at katachi's
     * own class.
     *
     * <p>A processor cannot pick its own output path, because it does not know the key it was
     * registered under, so the plugin passes {@code output} for the internal ones.
     */
    private static final Map<String, Map<String, String>> DEFAULT_ARGS = defaultArgs();

    private static Map<String, Map<String, String>> defaultArgs() {
        Map<String, String> templatesJson = new LinkedHashMap<>();
        templatesJson.put("output", INTERNAL_TEMPLATES_JSON_DIR + "/templateDescription.json");
        Map<String, String> definitionJson = new LinkedHashMap<>();
        definitionJson.put("output", INTERNAL_DEFINITION_JSON_DIR + "/definition.json");
        Map<String, Map<String, String>> defaults = new LinkedHashMap<>();
        defaults.put(INTERNAL_TEMPLATES_JSON_KEY, Collections.unmodifiableMap(templatesJson));
        defaults.put(INTERNAL_DEFINITION_JSON_KEY, Collections.unmodifiableMap(definitionJson));
        return Collections.unmodifiableMap(defaults);
    }

    /**
     * The description of each internal task while its key still points at katachi's own class.
     * An internal task gets no group, so that {@code ./gradlew tasks} does not offer it; the
     * description is for the IDE's Gradle tool window, where it still shows under "other".
     */
    private static final Map<String, String> INTERNAL_DESCRIPTIONS = internalDescriptions();

    private static Map<String, String> internalDescriptions() {
        Map<String, String> descriptions = new LinkedHashMap<>();
        descriptions.put(
                INTERNAL_TEMPLATES_JSON_KEY,
                "Internal: writes the template list as JSON for the katachi IDE plugin. "
                        + "Not meant to be run by hand.");
        // No outputs are declared for it in resolvedOutputs: it walks the project, so it has to
        // run every time, and an output declared on a task that never is up to date says nothing.
        descriptions.put(
                INTERNAL_DEFINITION_JSON_KEY,
                "Internal: writes the architecture definition (roles, layout, constraints, templates, "
                        + "matched files) as JSON for the katachi IDE plugin. Not meant to be run by hand.");
        return Collections.unmodifiableMap(descriptions);
    }

    /**
     * Keys may hold letters, digits, underscore and hyphen only.
     *
     * <p>A key becomes part of a Gradle task name, and is handed to katachi's entry point on its
     * command line; a comma, space or {@code =} would collide with how that command line is
     * split, or with {@code --arg=key=value}'s own syntax.
     */
    private static final Pattern KEY_PATTERN = Pattern.compile("[A-Za-z0-9_-]+");

    /**
     * A Kotlin-shaped fully qualified name: one or more {@code .}-separated identifiers.
     *
     * <p>Deliberately does not allow {@code $}, which is how the JVM spells a nested class
     * internally ({@code Outer$Inner}) but which is never how Kotlin source names one
     * ({@code Outer.Inner}). {@code entrypoint-discovery.md} dropped a fully qualified name
     * scheme for the same reason once already; this validation exists so the same trap is not
     * reopened here.
     */
    private static final Pattern CLASS_NAME_PATTERN =
            Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+");

    /** Registrations in the order {@link #register} was called, key to class name. */
    private final Map<String, String> registrations = new LinkedHashMap<>();
    private final Map<String, KatachiProcessorArgs> configuredArgs = new LinkedHashMap<>();
    private final Map<String, KatachiProcessorOutputs> declaredOutputs = new LinkedHashMap<>();
    private final KatachiDocsOptions docs;
    private final KatachiTemplateOptions template;
    private final KatachiDiffOptions diff;
    private final List<Consumer<String>> keyAddedListeners = new ArrayList<>();

    /**
     * Made by Gradle for {@link KatachiExtension}; a build script does not call it.
     *
     * @param objects what makes the blocks {@link #docs(Action)}, {@link #template(Action)} and
     *     {@link #diff(Action)} configure, so that a Groovy closure given to one of their own
     *     methods, such as {@link KatachiDiffOptions#markdown(Action)}, runs against its block too.
     */
    @Inject
    public KatachiProcessors(ObjectFactory objects) {
        this.docs = objects.newInstance(KatachiDocsOptions.class);
        this.template = objects.newInstance(KatachiTemplateOptions.class);
        this.diff = objects.newInstance(KatachiDiffOptions.class);
    }

    /**
     * Registers a processor, and the Gradle task that runs it.
     *
     * @param key the name the processor's task is derived from: {@code katachi} followed by the
     *     key with its first letter upper-cased, so {@code "layout"} runs as
     *     {@code katachiLayout}. Letters, digits, underscore and hyphen only -- comma, whitespace
     *     and {@code =} are refused because they collide with how katachi's command line is
     *     split.
     * @param className the processor's fully qualified Kotlin class or object name, e.g.
     *     {@code "me.tbsten.katachi.check.LayoutCheck"}. Refused if it contains {@code $}: that
     *     is the JVM's own spelling of a nested class and cannot be written into the generated
     *     Kotlin source, which needs {@code Outer.Inner} instead. Registering a key this plugin
     *     registers by default ({@code docs}) replaces it rather than failing.
     * @throws InvalidUserDataException when {@code key} is blank or holds a character other than
     *     a letter, digit, underscore or hyphen; when {@code key} was already registered, naming
     *     the class name it already points at; or when {@code className} is not a dotted
     *     sequence of Kotlin identifiers; or when the module already has a task by the name this
     *     key would give its processor.
     */
    public void register(String key, String className) {
        if (key == null || key.isEmpty() || !KEY_PATTERN.matcher(key).matches()) {
            throw new InvalidUserDataException(
                    "Invalid katachi processor key \"" + key + "\". "
                            + "Keys may hold only letters, digits, underscore and hyphen "
                            + "(comma, whitespace and \"=\" are refused because the key "
                            + "becomes part of a Gradle task name and --arg=key=value splits on "
                            + "\"=\").");
        }
        if (registrations.containsKey(key)) {
            throw new InvalidUserDataException(
                    "katachi processor key \"" + key + "\" is already registered, pointing at "
                            + registrations.get(key) + ". "
                            + "Each key may be registered only once; pick a different key or "
                            + "remove the earlier registration.");
        }
        if (className == null || !CLASS_NAME_PATTERN.matcher(className).matches()) {
            if (className != null && className.contains("$")) {
                throw new InvalidUserDataException(
                        "Invalid katachi processor class name \"" + className + "\" for key \""
                                + key + "\". "
                                + "\"$\" is the JVM's own way of writing a nested class "
                                + "internally; write it the way Kotlin source does instead, e.g. "
                                + "\"com.example.Outer.Inner\".");
            }
            throw new InvalidUserDataException(
                    "Invalid katachi processor class name \"" + className + "\" for key \""
                            + key + "\". "
                            + "Expected a fully qualified Kotlin class or object name, e.g. "
                            + "\"me.tbsten.katachi.check.LayoutCheck\".");
        }
        boolean isNewKey = !DEFAULT_REGISTRATIONS.containsKey(key);
        if (isNewKey) {
            // Before the put, so a listener that refuses the key (a task name collision) leaves
            // the registry as it was.
            for (Consumer<String> listener : keyAddedListeners) {
                listener.accept(key);
            }
        }
        registrations.put(key, className);
    }

    /**
     * Calls {@code listener} with every processor key this module can run: the ones already
     * known, right away, and every one {@link #register} adds from now on.
     *
     * <p>A {@link #register} that replaces a default key ({@code docs}) is not reported again --
     * the key, and so its task, already exists. Package-private: {@link KatachiPlugin} is the
     * only reader, and it registers one task per reported key.
     */
    void whenKeyAdded(Consumer<String> listener) {
        for (String key : getRegistrations().keySet()) {
            listener.accept(key);
        }
        keyAddedListeners.add(listener);
    }

    /**
     * The name of the task that runs the processor registered as {@code key}: {@code katachi}
     * followed by {@code key} with its first letter upper-cased.
     */
    static String taskNameOf(String key) {
        return "katachi" + Character.toUpperCase(key.charAt(0)) + key.substring(1);
    }

    /**
     * Registers a processor and gives it the arguments it always runs with.
     *
     * <p>The arguments are this module's defaults: a {@code --arg} of the same name on the
     * command line wins, so one run can still differ without the build script changing. They are
     * sent only when {@code key}'s own task runs.
     *
     * <pre>{@code
     * katachi {
     *     processors {
     *         register("roleNames", "com.example.processors.RoleNames") {
     *             arg("prefix", "domain")
     *         }
     *     }
     * }
     * }</pre>
     *
     * @see #register(String, String)
     */
    public void register(String key, String className, Action<? super KatachiProcessorArgs> action) {
        register(key, className);
        configure(key, action);
    }

    /**
     * Gives an already registered processor the arguments it always runs with.
     *
     * <p>The one to reach for when the registration is katachi's own -- {@code docs} is
     * registered by default, so there is nothing to call {@link #register} for. Its typed block
     * {@link #docs(Action)} is the better door for that one; this stays for a processor whose
     * arguments katachi does not know.
     *
     * @throws InvalidUserDataException when the key is not one a processor may have, or when the
     *     same key is configured twice.
     */
    public void args(String key, Action<? super KatachiProcessorArgs> action) {
        if (key == null || key.isEmpty() || !KEY_PATTERN.matcher(key).matches()) {
            throw new InvalidUserDataException(
                    "Invalid katachi processor key \"" + key + "\" in args(...). "
                            + "Keys may hold only letters, digits, underscore and hyphen.");
        }
        configure(key, action);
    }

    private void configure(String key, Action<? super KatachiProcessorArgs> action) {
        if (configuredArgs.containsKey(key)) {
            throw new InvalidUserDataException(
                    "katachi processor key \"" + key + "\" is configured twice. "
                            + "Write one block per key, holding every argument that key needs.");
        }
        KatachiProcessorArgs args = new KatachiProcessorArgs(key);
        action.execute(args);
        configuredArgs.put(key, args);
    }

    /**
     * Declares what a processor reads and writes, so that its task can be up to date or come
     * from the build cache.
     *
     * <p>Without this, a processor task runs every time. See {@link KatachiProcessorOutputs} for
     * what the declaration promises. The key does not have to be registered yet, and may be one
     * of the defaults: {@code outputs("docs") { readsProjectFiles = false }} lets
     * {@code katachiDocs} be up to date, which is only right for a definition whose every role
     * with a {@code ktFileContent { }} (or another constraint that describes itself with an
     * example file) names an {@code example(...)}.
     *
     * <pre>{@code
     * katachi {
     *     processors {
     *         register("roleNames", "com.example.processors.RoleNames")
     *         outputs("roleNames") {
     *             readsProjectFiles = false
     *             outputDir = "build/katachi/roleNames"
     *         }
     *     }
     * }
     * }</pre>
     *
     * @throws InvalidUserDataException when the key is not one a processor may have, or when the
     *     same key is declared twice.
     */
    public void outputs(String key, Action<? super KatachiProcessorOutputs> action) {
        if (key == null || key.isEmpty() || !KEY_PATTERN.matcher(key).matches()) {
            throw new InvalidUserDataException(
                    "Invalid katachi processor key \"" + key + "\" in outputs(...). "
                            + "Keys may hold only letters, digits, underscore and hyphen.");
        }
        if (declaredOutputs.containsKey(key)) {
            throw new InvalidUserDataException(
                    "katachi processor key \"" + key + "\" has outputs(...) declared twice. "
                            + "Write one block per key, holding the whole declaration.");
        }
        KatachiProcessorOutputs outputs = new KatachiProcessorOutputs(key);
        action.execute(outputs);
        declaredOutputs.put(key, outputs);
    }

    /**
     * What the task of {@code key} is told about its processor's reads and writes: katachi's own
     * declaration for its documentation processor, with {@link #outputs} laid over it.
     *
     * <p>katachi's declaration applies only while {@code docs} still points at katachi's own
     * class. A replacement is unknown code, so it starts from "reads the project".
     */
    KatachiProcessorOutputs resolvedOutputs(String key) {
        KatachiProcessorOutputs base = new KatachiProcessorOutputs(key);
        base.setReadsProjectFiles(true);
        if (INTERNAL_TEMPLATES_JSON_KEY.equals(key) && isDefaultRegistration(key)) {
            // DescribeTemplatesJson reads the declarations only, like the documentation processor,
            // and writes the one file under this directory.
            base.setReadsProjectFiles(false);
            base.setOutputDir(INTERNAL_TEMPLATES_JSON_DIR);
        }
        if (KatachiDocsOptions.KEY.equals(key)
                && DEFAULT_REGISTRATIONS.get(key).equals(getRegistrations().get(key))) {
            // GenerateDocumentation stays declared as reading the project: a role whose
            // constraint describes itself with an example file (ktFileContent { }) and that names
            // no example(...) gets the first matching file of the project on its page, and no
            // input of the task changes with those files. The rest is what
            // outputs("docs") { readsProjectFiles = false } needs to make the task cacheable: it
            // writes nothing but its outputDir, nothing at all in check mode, and a part of it with
            // `only`.
            base.setOutputDir(KatachiDocsOptions.DEFAULT_OUTPUT_DIR);
            base.setOutputDirArg("outputDir");
            base.writesNothingWhen("mode", KatachiDocsMode.CHECK.wireName());
            base.writesPartOfOutputDirWithArg(KatachiDocsOptions.ONLY_ARG);
        }
        KatachiProcessorOutputs declared = declaredOutputs.get(key);
        return declared == null ? base : base.overriddenBy(declared);
    }

    /** Whether {@code key} is registered by default and still points at katachi's own class. */
    private boolean isDefaultRegistration(String key) {
        String registered = registrations.get(key);
        return DEFAULT_REGISTRATIONS.containsKey(key)
                && (registered == null || registered.equals(DEFAULT_REGISTRATIONS.get(key)));
    }

    /**
     * The description of {@code key}'s task when it is one of katachi's internal tasks, which get
     * no group; {@code null} for every other key, a replaced internal one included.
     *
     * <p>Package-private: {@link KatachiPlugin} reads it when it configures the task.
     */
    String internalDescriptionOf(String key) {
        if (!key.startsWith("internal") || !isDefaultRegistration(key)) {
            return null;
        }
        return INTERNAL_DESCRIPTIONS.get(key);
    }

    /** What each default task does, said after the class name in {@code ./gradlew tasks}. */
    private static final Map<String, String> PURPOSES = purposes();

    private static Map<String, String> purposes() {
        Map<String, String> purposes = new LinkedHashMap<>();
        purposes.put("docs", "Writes the architecture's documentation (Markdown, or --arg mode=...).");
        purposes.put("diff", "Reports what changed in the architecture between two points (--arg before=... after=...).");
        purposes.put("template", "Generates files from a Role's template: --arg template=<role.id>; "
                + "the names are listed by katachiTemplates.");
        purposes.put("templates", "Lists the templates that katachiTemplate can generate.");
        purposes.put("resolveRole", "Tells which Role a path belongs to: --arg path=<path>.");
        return Collections.unmodifiableMap(purposes);
    }

    /**
     * What {@code key}'s task does, in a sentence, while it is still katachi's own processor;
     * {@code null} for a key the build registered itself.
     *
     * <p>Package-private: {@link KatachiPlugin} appends it to the description.
     */
    String purposeOf(String key) {
        return isDefaultRegistration(key) ? PURPOSES.get(key) : null;
    }

    /**
     * Where the task of {@code key} is to write {@code definition-errors.json}, or {@code null}
     * when it is not the definition task: another key, or {@code internalDefinitionJson}
     * registered again with a class of the user's own, which does not know the option.
     *
     * <p>Package-private: {@link KatachiPlugin} reads it when it configures the task.
     */
    String definitionErrorsPathOf(String key) {
        if (!INTERNAL_DEFINITION_JSON_KEY.equals(key) || !isDefaultRegistration(key)) {
            return null;
        }
        return INTERNAL_DEFINITION_ERRORS_PATH;
    }

    /** What {@code katachiDocs} is given every run. See {@link #docs(Action)}. */
    public KatachiDocsOptions getDocs() {
        return docs;
    }

    /**
     * Configures the documentation processor katachi ships.
     *
     * <p>Typed, unlike {@link #args}, because these argument names are katachi's own and part of
     * its public surface: a typo in {@code outputDir} belongs in the IDE rather than at the end
     * of a run. What a project writes itself keeps going through the string form.
     *
     * <pre>{@code
     * katachi {
     *     processors {
     *         docs {
     *             outputDir = rootProject.layout.projectDirectory.dir("docs")
     *         }
     *     }
     * }
     * }</pre>
     */
    public void docs(Action<? super KatachiDocsOptions> action) {
        action.execute(docs);
    }

    /** What {@code katachiDiff} is given every run. See {@link #diff(Action)}. */
    public KatachiDiffOptions getDiff() {
        return diff;
    }

    /**
     * Configures the diff report processor katachi ships.
     *
     * <p>Typed for the same reason {@link #docs(Action)} is. What is written here is each run's
     * default; a {@code --arg} of the same name on the command line wins.
     *
     * <pre>{@code
     * katachi {
     *     processors {
     *         diff {
     *             before = "origin/main"
     *             weights = listOf("Domain=2")
     *             maxFiles = 50
     *         }
     *     }
     * }
     * }</pre>
     */
    public void diff(Action<? super KatachiDiffOptions> action) {
        action.execute(diff);
    }

    /** What {@code katachiTemplate} is given every run. See {@link #template(Action)}. */
    public KatachiTemplateOptions getTemplate() {
        return template;
    }

    /**
     * Configures the template processor katachi ships.
     *
     * <p>Typed for the same reason {@link #docs(Action)} is. {@code template} is registered by
     * default, so there is nothing to {@link #register}; a template's own parameters are accepted
     * as {@code --arg} without any configuration here.
     *
     * <pre>{@code
     * katachi {
     *     processors {
     *         template {
     *             onExisting = KatachiOnExisting.SKIP
     *         }
     *     }
     * }
     * }</pre>
     */
    public void template(Action<? super KatachiTemplateOptions> action) {
        action.execute(template);
    }

    /**
     * Every processor this module can run, key to fully qualified class name: what
     * {@link #register} was called with, on top of what this plugin registers by default.
     *
     * <p>The user's own registration of a default key replaces it. Order is not meaningful --
     * {@link KatachiEntryPointSource#render} sorts by key so that reordering a build script
     * cannot change the generated text.
     *
     * <p>Package-private: only {@link KatachiPlugin}, in this same package, reads it to build the
     * entry point source. Nothing outside this plugin's own code has a reason to see the raw
     * registry rather than the generated processor it produces.
     */
    Map<String, String> getRegistrations() {
        Map<String, String> merged = new LinkedHashMap<>(DEFAULT_REGISTRATIONS);
        merged.putAll(registrations);
        return merged;
    }

    /** Every configured argument, by key: the typed blocks and the string form, merged. */
    Map<String, Map<String, String>> getConfiguredArgs() {
        Map<String, Map<String, String>> copy = new LinkedHashMap<>();
        Map<String, String> docsArgs = docs.toArgs();
        putTyped(copy, KatachiDocsOptions.KEY, docsArgs, !docsArgs.isEmpty(), "docs { }");
        Map<String, String> diffArgs = diff.toArgs();
        putTyped(copy, KatachiDiffOptions.KEY, diffArgs, !diffArgs.isEmpty(), "diff { }");
        putTyped(
                copy,
                KatachiTemplateOptions.KEY,
                template.toArgs(),
                template.isConfigured(),
                "template { }");
        for (Map.Entry<String, Map<String, String>> entry : DEFAULT_ARGS.entrySet()) {
            if (isDefaultRegistration(entry.getKey())) {
                copy.put(entry.getKey(), entry.getValue());
            }
        }
        for (Map.Entry<String, KatachiProcessorArgs> entry : configuredArgs.entrySet()) {
            // Laid over the defaults name by name, so that an arg the user did not set keeps its default.
            Map<String, String> merged = new LinkedHashMap<>();
            Map<String, String> defaults = copy.get(entry.getKey());
            if (defaults != null) {
                merged.putAll(defaults);
            }
            merged.putAll(entry.getValue().getValues());
            copy.put(entry.getKey(), merged);
        }
        return Collections.unmodifiableMap(copy);
    }

    /**
     * Records what a typed block configured, and refuses the same key being configured twice.
     */
    private void putTyped(
            Map<String, Map<String, String>> collected,
            String key,
            Map<String, String> typed,
            boolean configured,
            String blockName) {
        if (!configured) {
            return;
        }
        if (configuredArgs.containsKey(key)) {
            throw new InvalidUserDataException(
                    "processors { " + blockName + " } and processors { args(\"" + key
                            + "\") { } } both configure \"" + key + "\". They mean the same "
                            + "thing, so one of the two is being ignored; keep the typed "
                            + blockName + " and remove the other.");
        }
        if (typed.isEmpty()) {
            return;
        }
        collected.put(key, typed);
    }
}
