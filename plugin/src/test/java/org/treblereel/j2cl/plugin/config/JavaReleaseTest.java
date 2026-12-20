package org.treblereel.j2cl.plugin.config;

import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.apache.maven.model.Build;
import org.apache.maven.model.Model;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.util.xml.Xpp3Dom;
import org.junit.jupiter.api.Test;
import org.treblereel.j2cl.plugin.task.OutputTypes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaReleaseTest {

    private static final int RUNTIME = 25;

    @Test
    void defaultsTo21() {
        assertEquals(21, JavaRelease.resolve(null, project(), new Properties(), RUNTIME));
    }

    @Test
    void readsMavenCompilerReleaseProperty() {
        MavenProject project = project();
        project.getProperties().setProperty("maven.compiler.release", "17");
        assertEquals(17, JavaRelease.resolve(null, project, new Properties(), RUNTIME));
    }

    @Test
    void commandLinePropertyWinsOverPom() {
        MavenProject project = project();
        project.getProperties().setProperty("maven.compiler.release", "17");
        Properties commandLine = new Properties();
        commandLine.setProperty("maven.compiler.release", "23");
        assertEquals(23, JavaRelease.resolve(null, project, commandLine, RUNTIME));
    }

    @Test
    void compilerPluginConfigurationWinsOverProperty() {
        MavenProject project = project();
        project.getProperties().setProperty("maven.compiler.release", "17");
        compiler(project).setConfiguration(release("23"));
        assertEquals(23, JavaRelease.resolve(null, project, new Properties(), RUNTIME));
    }

    @Test
    void readsDefaultCompileExecution() {
        MavenProject project = project();
        PluginExecution other = new PluginExecution();
        other.setId("default-testCompile");
        other.setConfiguration(release("25"));
        PluginExecution compile = new PluginExecution();
        compile.setId("default-compile");
        compile.setConfiguration(release("17"));
        compiler(project).setExecutions(List.of(other, compile));
        assertEquals(17, JavaRelease.resolve(null, project, new Properties(), RUNTIME));
    }

    @Test
    void fallsBackToSource() {
        MavenProject project = project();
        project.getProperties().setProperty("maven.compiler.source", "17");
        project.getProperties().setProperty("maven.compiler.target", "17");
        assertEquals(17, JavaRelease.resolve(null, project, new Properties(), RUNTIME));
    }

    @Test
    void compilerSourceWinsOverSourceProperty() {
        MavenProject project = project();
        project.getProperties().setProperty("maven.compiler.source", "17");
        compiler(project).setConfiguration(option("source", "11"));
        assertEquals(11, JavaRelease.resolve(null, project, new Properties(), RUNTIME));
    }

    @Test
    void releaseInAnyFormWinsOverSource() {
        MavenProject project = project();
        compiler(project).setConfiguration(option("source", "11"));
        project.getProperties().setProperty("maven.compiler.release", "17");
        assertEquals(17, JavaRelease.resolve(null, project, new Properties(), RUNTIME));
    }

    @Test
    void pluginParameterWinsOverCompiler() {
        MavenProject project = project();
        compiler(project).setConfiguration(release("17"));
        assertEquals(24, JavaRelease.resolve("24", project, new Properties(), RUNTIME));
    }

    @Test
    void ignoresUnresolvedExpressionsAndAcceptsOldForm() {
        MavenProject project = project();
        compiler(project).setConfiguration(release("${java.release}"));
        project.getProperties().setProperty("maven.compiler.release", "1.8");
        assertEquals(8, JavaRelease.resolve(" ", project, new Properties(), RUNTIME));
    }

    @Test
    void rejectsReleaseNewerThanRuntime() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> JavaRelease.resolve("26", project(), new Properties(), RUNTIME));
        assertTrue(error.getMessage().contains("newer than the JDK running Maven (25)"), error.getMessage());
    }

    @Test
    void rejectsInvalidValue() {
        MavenProject project = project();
        project.getProperties().setProperty("maven.compiler.release", "twenty");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> JavaRelease.resolve(null, project, new Properties(), RUNTIME));
        assertTrue(error.getMessage().contains("maven.compiler.release"), error.getMessage());
    }

    @Test
    void releaseIsPartOfTheCacheKey() {
        BuildConfig config = new BuildConfig(List.of(), List.of(), null, "app.js", "web", "SIMPLE",
                Map.of(), false, null, false, "ECMASCRIPT_2017", true, "BROWSER", Map.of());
        String at21 = ConfigurationFingerprint.hash(config, OutputTypes.BYTECODE, "");
        String at17 = ConfigurationFingerprint.hash(config.release(17), OutputTypes.BYTECODE, "");
        assertNotEquals(at21, at17);
    }

    private static MavenProject project() {
        Model model = new Model();
        model.setBuild(new Build());
        return new MavenProject(model);
    }

    private static Plugin compiler(MavenProject project) {
        Plugin plugin = new Plugin();
        plugin.setGroupId("org.apache.maven.plugins");
        plugin.setArtifactId("maven-compiler-plugin");
        project.getBuild().addPlugin(plugin);
        return plugin;
    }

    private static Xpp3Dom release(String value) {
        return option("release", value);
    }

    private static Xpp3Dom option(String name, String value) {
        Xpp3Dom configuration = new Xpp3Dom("configuration");
        Xpp3Dom option = new Xpp3Dom(name);
        option.setValue(value);
        configuration.addChild(option);
        return configuration;
    }
}
