package me.tbsten.katachi.gradle;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.gradle.api.InvalidUserDataException;
import org.gradle.api.file.Directory;

/**
 * What {@code katachiDocs} is given every run, written in {@code build.gradle.kts}.
 *
 * <p>Typed rather than a string map, because these arguments are katachi's own and their spelling
 * is part of its public surface: a typo in {@code outputDir} should be a red squiggle in the IDE,
 * not a message at the end of a Gradle run. Everything a project writes itself keeps going through
 * {@code processors { args("key") { } }}, which stays strings on both sides.
 *
 * <p>A {@code --arg} of the same name on the command line wins, so what is written here is the
 * project's default rather than a lock.
 *
 * <pre>{@code
 * katachi {
 *     architecture = "com.example.projectArchitecture"
 *     processors {
 *         docs {
 *             outputDir = "docs/architecture"
 *         }
 *     }
 * }
 * }</pre>
 */
public class KatachiDocsOptions {

    /** The registry key these arguments are for. Not configurable: it is katachi's own. */
    static final String KEY = "docs";

    /**
     * Where the documentation processor writes when {@code outputDir} is not given. A copy of
     * {@code DEFAULT_OUTPUT_DIR} in {@code GenerateDocumentation.kt}; the plugin declares it as
     * the task's output, which Gradle watches once {@code outputs("docs") { readsProjectFiles =
     * false }} makes the task cacheable, so the two have to agree.
     */
    static final String DEFAULT_OUTPUT_DIR = "build/katachi/docs";

    /** The argument {@link #setOnly} becomes. */
    static final String ONLY_ARG = "only";

    private String outputDir;
    private KatachiDocsMode mode;
    private List<String> only;

    /** Where the pages go, as the command line will carry it. */
    public Object getOutputDir() {
        return outputDir;
    }

    /**
     * Sets where the pages go.
     *
     * <p>Takes what Gradle takes for a path elsewhere: a {@code String} relative to this module's
     * directory, or a {@link Directory} / {@link File}, which are carried as their absolute path
     * so that {@code rootProject.layout.projectDirectory.dir("docs")} lands where it reads.
     *
     * <p>Left unset, the processor's own default applies, which is {@code build/katachi/docs}.
     *
     * <p><strong>The output directory becomes katachi's.</strong> A {@code *.md} this run did not
     * produce is deleted from it, so pointing this at a directory holding handwritten Markdown
     * loses that Markdown. Files that are not {@code *.md} are left alone. Pointing it outside
     * {@code build/} also puts the generated pages in front of {@code gitTracked()}, which
     * reports a file no role declares -- declare them in a role's {@code layout { }}, or keep the
     * output under {@code build/}.
     *
     * @throws InvalidUserDataException when the value is not a path, or when a relative one
     *     climbs out of the module with {@code ".."}.
     */
    public void setOutputDir(Object outputDir) {
        if (outputDir == null) {
            throw new InvalidUserDataException(
                    "katachi { processors { docs { outputDir = ... } } } was given no value. "
                            + "Leave it out entirely to keep the default, build/katachi/docs.");
        }
        if (outputDir instanceof Directory) {
            this.outputDir = ((Directory) outputDir).getAsFile().getAbsolutePath();
            return;
        }
        if (outputDir instanceof File) {
            this.outputDir = ((File) outputDir).getAbsolutePath();
            return;
        }
        if (outputDir instanceof CharSequence) {
            String path = outputDir.toString();
            if (path.isEmpty()) {
                throw new InvalidUserDataException(
                        "katachi { processors { docs { outputDir = \"\" } } } is empty. Leave it "
                                + "out entirely to keep the default, build/katachi/docs.");
            }
            for (String segment : path.split("[/\\\\]")) {
                if ("..".equals(segment)) {
                    throw new InvalidUserDataException(
                            "katachi { processors { docs { outputDir = \"" + path + "\" } } } "
                                    + "climbs out of this module with \"..\". Write a path under "
                                    + "the module, or hand it a Directory: "
                                    + "outputDir = rootProject.layout.projectDirectory.dir(\"docs\").");
                }
            }
            this.outputDir = path;
            return;
        }
        throw new InvalidUserDataException(
                "katachi { processors { docs { outputDir = ... } } } was given a "
                        + outputDir.getClass().getName()
                        + ". Write a String relative to this module, or a Directory / File, e.g. "
                        + "outputDir = \"build/katachi/docs\" or "
                        + "outputDir = rootProject.layout.projectDirectory.dir(\"docs\").");
    }

    /** Whether a run writes the pages or only compares them against what is on disk. */
    public KatachiDocsMode getMode() {
        return mode;
    }

    /**
     * Sets whether a run writes the pages or only compares them.
     *
     * <p>{@link KatachiDocsMode#CHECK} writes nothing and fails the task when the pages on disk
     * are not what this definition produces, which is what a CI step wants. Left unset, the
     * processor's own default applies, which is {@link KatachiDocsMode#WRITE}.
     */
    public void setMode(KatachiDocsMode mode) {
        if (mode == null) {
            throw new InvalidUserDataException(
                    "katachi { processors { docs { mode = ... } } } was given no value. Leave it "
                            + "out entirely to keep the default, WRITE.");
        }
        this.mode = mode;
    }

    /** The groups and roles whose pages are written, or {@code null} for every one. */
    public List<String> getOnly() {
        return only;
    }

    /**
     * Sets the groups and roles whose pages are written, by qualified name.
     *
     * <p>{@code "App.Feature.Screen"} is the page of that role, {@code "App.Feature"} the page of
     * that group, and {@code "App.Feature.**"} that page and the page of everything in the group.
     * Several entries add up. The pages left out are neither written nor removed. A name the
     * definition does not have fails the run, listing the names it does have. Left unset, every
     * page is written.
     *
     * @throws InvalidUserDataException when given {@code null} or an empty list, or an entry that
     *     is empty or holds a comma, which is how the entries are separated on the command line.
     */
    public void setOnly(List<String> only) {
        if (only == null || only.isEmpty()) {
            throw new InvalidUserDataException(
                    "katachi { processors { docs { only = ... } } } was given no value. Leave it "
                            + "out entirely to write the page of every group and role.");
        }
        for (String entry : only) {
            if (entry == null || entry.isEmpty() || entry.contains(",")) {
                throw new InvalidUserDataException(
                        "Invalid katachi { processors { docs { only = ... } } } entry \"" + entry
                                + "\". Write one qualified group or role name per entry, e.g. "
                                + "listOf(\"App.Feature.**\", \"Domain.UseCase\").");
            }
        }
        this.only = new ArrayList<>(only);
    }

    /**
     * These options as the {@code --arg} values they become.
     *
     * <p>Only what was set. An option left alone is absent rather than sent as its default, so the
     * default lives in the processor and is not copied here where the two could drift apart.
     */
    Map<String, String> toArgs() {
        Map<String, String> args = new LinkedHashMap<>();
        if (outputDir != null) {
            args.put("outputDir", outputDir);
        }
        if (mode != null) {
            args.put("mode", mode.wireName());
        }
        if (only != null) {
            args.put(ONLY_ARG, String.join(",", only));
        }
        return args;
    }
}
