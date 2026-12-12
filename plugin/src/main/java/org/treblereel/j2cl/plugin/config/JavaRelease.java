package org.treblereel.j2cl.plugin.config;

import java.util.Properties;
import java.util.function.Supplier;

import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.xml.Xpp3Dom;

/**
 * The Java release the plugin compiles at: the language level of javac and the J2CL transpiler, and the
 * {@code SourceVersion} annotation processors see. Turbine compiles modules without processors at the version of
 * the JDK running Maven.
 *
 * <p>Taken, in this order, from the plugin's {@code release} parameter; from the {@code release} of
 * maven-compiler-plugin (its configuration, then that of its {@code default-compile} execution); from the
 * {@code maven.compiler.release} property (from the command line, then the POM); then the same for
 * {@code source} and {@code maven.compiler.source}; and otherwise {@value #DEFAULT}.
 */
public final class JavaRelease {

    public static final int DEFAULT = 21;

    private static final String COMPILER_PLUGIN = "org.apache.maven.plugins:maven-compiler-plugin";

    private JavaRelease() {
    }

    /**
     * @param configured the plugin's {@code release} parameter, or {@code null}
     * @param userProperties the session's user properties, i.e. {@code -D} on the command line
     * @throws IllegalArgumentException if the release is not a number, or is newer than the JDK running Maven
     */
    public static int resolve(String configured, MavenProject project, Properties userProperties) {
        return resolve(configured, project, userProperties, Runtime.version().feature());
    }

    static int resolve(String configured, MavenProject project, Properties userProperties, int runtime) {
        Integer release = parse(configured, () -> "the release parameter of j2cl-maven-plugin");
        // As in maven-compiler-plugin, a release, in any form, wins over a source.
        for (String option : new String[]{"release", "source"}) {
            if (release == null) {
                release = fromCompilerPlugin(project, option);
            }
            if (release == null) {
                release = fromProperty(project, userProperties, "maven.compiler." + option);
            }
        }
        if (release == null) {
            release = DEFAULT;
        }
        if (release > runtime) {
            throw new IllegalArgumentException("Java release " + release + " is newer than the JDK running Maven ("
                    + runtime + "). Run Maven on JDK " + release + " or later, or set a lower release.");
        }
        return release;
    }

    private static Integer fromCompilerPlugin(MavenProject project, String option) {
        Plugin plugin = project.getPlugin(COMPILER_PLUGIN);
        if (plugin == null) {
            return null;
        }
        Integer value = parse(child(plugin.getConfiguration(), option),
                () -> "the " + option + " of maven-compiler-plugin");
        if (value != null) {
            return value;
        }
        for (PluginExecution execution : plugin.getExecutions()) {
            if ("default-compile".equals(execution.getId())) {
                return parse(child(execution.getConfiguration(), option),
                        () -> "the " + option + " of maven-compiler-plugin's default-compile execution");
            }
        }
        return null;
    }

    /** A property from the command line, else from the POM. */
    private static Integer fromProperty(MavenProject project, Properties userProperties, String name) {
        String value = userProperties.getProperty(name, project.getProperties().getProperty(name));
        return parse(value, () -> "the " + name + " property");
    }

    private static String child(Object configuration, String name) {
        if (configuration instanceof Xpp3Dom dom && dom.getChild(name) != null) {
            return dom.getChild(name).getValue();
        }
        return null;
    }

    /**
     * Returns {@code null} for a value that is missing, blank or an unresolved {@code ${...}} expression.
     * Accepts the old form {@code 1.8}.
     */
    static Integer parse(String value, Supplier<String> where) {
        if (value == null || value.isBlank() || value.contains("${")) {
            return null;
        }
        String version = value.trim();
        if (version.startsWith("1.")) {
            version = version.substring(2);
        }
        try {
            return Integer.parseInt(version);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid Java release '" + value + "' in " + where.get());
        }
    }
}
