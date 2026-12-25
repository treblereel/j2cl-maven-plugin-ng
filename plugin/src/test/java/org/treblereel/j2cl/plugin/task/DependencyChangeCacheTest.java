package org.treblereel.j2cl.plugin.task;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.apache.maven.artifact.DefaultArtifact;
import org.apache.maven.artifact.handler.DefaultArtifactHandler;
import org.apache.maven.model.Build;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.treblereel.j2cl.plugin.config.BuildConfig;
import org.treblereel.j2cl.plugin.context.BuildContext;
import org.treblereel.j2cl.plugin.context.BuildPreparation;
import org.treblereel.j2cl.plugin.context.DependencyGraph;
import org.treblereel.j2cl.plugin.log.BuildLog;
import org.treblereel.j2cl.plugin.model.Dependency;
import org.treblereel.j2cl.plugin.model.JarDependency;
import org.treblereel.j2cl.plugin.model.ReactorDependency;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** An unchanged library must be recompiled when the jars it compiles against change between two builds. */
class DependencyChangeCacheTest {
    @TempDir
    Path directory;

    @AfterEach
    void clearTasks() {
        TaskInput.clearCache();
    }

    @Test
    void reusesEverythingWhenNothingChanged() throws IOException {
        build(app(library(jar("b", "1", "b1"))));

        assertEquals(List.of(), build(app(library(jar("b", "1", "b1")))));
    }

    @Test
    void recompilesWhenADependencyReturnsToACachedVersion() throws IOException {
        build(app(library(jar("b", "1", "b1"))));
        build(app(library(jar("b", "2", "b2"))));

        assertEquals(List.of("library:BYTECODE", "app:BYTECODE"), build(app(library(jar("b", "1", "b1")))));
    }

    @Test
    void recompilesWhenADependencyIsRemoved() throws IOException {
        build(app(library(jar("b", "1", "b1"), jar("c", "1", "c1"))));

        assertEquals(List.of("library:BYTECODE", "app:BYTECODE"), build(app(library(jar("b", "1", "b1")))));
    }

    @Test
    void recompilesWhenADependencyIsReplacedByACachedOne() throws IOException {
        build(app(library(jar("b", "1", "b1"), jar("c", "1", "c1"))));
        build(app(library(jar("b", "1", "b1"), jar("d", "1", "d1"))));

        assertEquals(List.of("library:BYTECODE", "app:BYTECODE"),
                build(app(library(jar("b", "1", "b1"), jar("c", "1", "c1")))));
    }

    @Test
    void recompilesWhenATransitiveDependencyIsRemoved() throws IOException {
        build(app(library(jar("b", "1", "b1", jar("c", "1", "c1")))));

        assertEquals(List.of("b:BYTECODE", "library:BYTECODE", "app:BYTECODE"),
                build(app(library(jar("b", "1", "b1")))));
    }

    @Test
    void recompilesWhenASnapshotChanges() throws IOException {
        build(app(library(jar("s", "1-SNAPSHOT", "abc"))));

        // The invalidation drops the consumers' whole markers, so their sources are prepared again as well.
        assertEquals(List.of("s:STRIPPED_SOURCES", "s:BYTECODE", "library:STRIPPED_SOURCES", "library:BYTECODE",
                "app:STRIPPED_SOURCES", "app:BYTECODE"), build(app(library(jar("s", "1-SNAPSHOT", "xyz")))));
    }

    @Test
    void recompilesWhenASnapshotChangedWhileTheLibraryWasNotPartOfTheBuild() throws IOException {
        build(app(library(jar("s", "1-SNAPSHOT", "abc"))));
        build(app(jar("s", "1-SNAPSHOT", "xyz")));

        assertEquals(List.of("library:BYTECODE", "app:BYTECODE"),
                build(app(library(jar("s", "1-SNAPSHOT", "xyz")))));
    }

    @Test
    void recompilesOnTheNextRebuildInTheSameContext() throws IOException {
        try (BuildContext context = context()) {
            build(app(library(jar("b", "1", "b1"), jar("c", "1", "c1"))), context);

            assertEquals(List.of("library:BYTECODE", "app:BYTECODE"),
                    build(app(library(jar("b", "1", "b1"))), context));
        }
    }

    /** Runs a source stage and a compiled stage of every module, dependencies first; returns those not cached. */
    private List<String> build(ReactorDependency root) throws IOException {
        try (BuildContext context = context()) {
            return build(root, context);
        }
    }

    private List<String> build(ReactorDependency root, BuildContext context) {
        TaskInput.clearCache();
        BuildPreparation.prepare(root, context);
        List<Dependency> modules = new ArrayList<>(DependencyGraph.collect(root).modules());
        java.util.Collections.reverse(modules);
        List<String> executed = new ArrayList<>();
        for (Dependency module : modules) {
            for (OutputTypes stage : List.of(OutputTypes.STRIPPED_SOURCES, OutputTypes.BYTECODE)) {
                new TaskInput(module, context, LOG) {
                    public OutputTypes getOutputTypes() { return stage; }
                    public void process() { executed.add(module.artifactId() + ":" + stage); }
                }.runTask().join();
            }
        }
        return executed;
    }

    private JarDependency library(Dependency... dependencies) throws IOException {
        return jar("library", "1", "library", dependencies);
    }

    private JarDependency jar(String id, String version, String content, Dependency... dependencies)
            throws IOException {
        Path file = Files.writeString(directory.resolve(id + "-" + version + ".jar"), content);
        var artifact = new DefaultArtifact("test", id, version, "compile", "jar", null,
                new DefaultArtifactHandler("jar"));
        artifact.setFile(file.toFile());
        return new JarDependency(artifact, null) {
            public Collection<Dependency> getDependencies() { return List.of(dependencies); }
        };
    }

    private ReactorDependency app(Dependency... dependencies) throws IOException {
        Path sources = Files.createDirectories(directory.resolve("app"));
        Files.writeString(sources.resolve("App.java"), "app");
        return new ReactorDependency(null, null) {
            public String key() { return "app"; }
            public String artifactId() { return "app"; }
            public List<Path> getHashPaths() { return List.of(sources); }
            public Collection<Dependency> getDependencies() { return List.of(dependencies); }
        };
    }

    private BuildContext context() {
        MavenProject project = new MavenProject();
        Build build = new Build();
        build.setDirectory(directory.toString());
        project.setBuild(build);
        BuildConfig config = new BuildConfig(List.of(), List.of(), null, "app.js", directory.resolve("web").toString(),
                "SIMPLE_OPTIMIZATIONS", Map.of(), false, null, false, "ECMASCRIPT_2017", true, "BROWSER", Map.of());
        return new BuildContext(project, config, null, null);
    }

    private static final BuildLog LOG = (BuildLog) Proxy.newProxyInstance(BuildLog.class.getClassLoader(),
            new Class<?>[]{BuildLog.class}, (proxy, method, args) -> null);
}
