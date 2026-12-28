package org.treblereel.j2cl.plugin.task;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void recompilesWhenACachedDependencyIsAddedBack() throws IOException {
        build(app(library(jar("b", "1", "b1"), jar("c", "1", "c1"))));
        build(app(library(jar("b", "1", "b1"))));

        assertEquals(List.of("library:BYTECODE", "app:BYTECODE"),
                build(app(library(jar("b", "1", "b1"), jar("c", "1", "c1")))));
    }

    @Test
    void keepsABranchThatDoesNotSeeTheChange() throws IOException {
        build(app(library(jar("b", "1", "b1"), jar("c", "1", "c1")), jar("other", "1", "other", jar("d", "1", "d1"))));

        assertEquals(List.of("library:BYTECODE", "app:BYTECODE"),
                build(app(library(jar("b", "1", "b1")), jar("other", "1", "other", jar("d", "1", "d1")))));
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
        // As in watch: the tasks of the first build stay in memory, and those of unchanged modules are reused.
        try (BuildContext context = context()) {
            build(app(library(jar("b", "1", "b1"), jar("c", "1", "c1"))), context);

            assertEquals(List.of("library:BYTECODE", "app:BYTECODE"),
                    build(app(library(jar("b", "1", "b1"))), context));
        }
    }

    @Test
    void checksLibraryClasspathEvenWhenTheRootStillSeesTheSameJars() throws IOException {
        try (BuildContext context = context()) {
            JarDependency c = sourceJar("C", "");
            compileRoot(context, sourceJar("App", "public Lib lib;", sourceJar("Lib", "public C value;", c), c));

            // The root still sees Lib and C. Only Lib has lost access to C.
            TaskInput.clearCache();
            JarDependency lib = sourceJar("Lib", "public C value;");
            assertLibraryCompilationFails(context, sourceJar("App", "public Lib lib;", lib, c), lib);
        }
    }

    @Test
    void checksLibraryClasspathWhenOnlyTheRootTaskWasEvicted() throws IOException {
        try (BuildContext context = context()) {
            context.setWatchMode(true);
            JarDependency c = sourceJar("C", "");
            JarDependency root = sourceJar("App", "public Lib lib;", sourceJar("Lib", "public C value;", c));
            compileRoot(context, root);

            // Simulate selective eviction between rebuilds. Lib's completed future remains in memory.
            TaskInput.clearCacheForDependency(root.key());
            Files.delete(context.getOutputDirectory().resolve(root.key()).resolve(".success"));
            JarDependency lib = sourceJar("Lib", "public C value;");
            assertLibraryCompilationFails(context, sourceJar("App", "public Lib lib;", lib), lib);
        }
    }

    @Test
    void cachedClosureOutputMatchesCleanBuildAfterReorderingTransitiveScripts() throws IOException {
        JarDependency a = scriptJar("A");
        JarDependency b = scriptJar("B");
        JarDependency original = scriptJar("Root", scriptJar("Lib", a, b));
        JarDependency reordered = scriptJar("Root", scriptJar("Lib", b, a));

        String first = optimizedScript(original);
        String cached = optimizedScript(reordered);
        try (BuildContext context = context()) {
            Files.move(context.getOutputDirectory(), directory.resolve("previous-cache"));
        }
        String clean = optimizedScript(reordered);

        assertNotEquals(first, clean, "Order must affect the scripts in this fixture");
        assertEquals(clean, cached);
    }

    private void assertLibraryCompilationFails(BuildContext context, JarDependency root, JarDependency lib) {
        Path failed = context.getOutputDirectory().resolve(lib.key()).resolve(".failed");
        assertTrue(Files.notExists(failed), "The initial library compilation must have succeeded");
        assertThrows(CompletionException.class, () -> compileRoot(context, root));
        // Not the message: on Windows Turbine runs in its own process and the exception has only its exit code.
        assertTrue(Files.isRegularFile(failed), "The library must have been recompiled and failed");
    }

    private void compileRoot(BuildContext context, JarDependency root) {
        BuildPreparation.prepare(root, context);
        TaskInputFactory.create(root, context, OutputTypes.BYTECODE, LOG).runTask().join();
    }

    private JarDependency sourceJar(String name, String members, Dependency... dependencies) throws IOException {
        Path file = directory.resolve(name + ".jar");
        if (Files.notExists(file)) {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
                zip.putNextEntry(new ZipEntry("test/" + name + ".java"));
                zip.write(("package test; public class " + name + " { " + members + " }").getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return jarDependency(name, "1", file, dependencies);
    }

    private String optimizedScript(JarDependency root) throws IOException {
        TaskInput.clearCache();
        try (BuildContext context = context()) {
            BuildPreparation.prepare(root, context);
            // These jars contain only plain JS. Supply the empty Java transpilation output.
            for (Dependency module : DependencyGraph.collect(root).modules()) {
                new TaskInput(module, context, LOG) {
                    public OutputTypes getOutputTypes() { return OutputTypes.TRANSPILED_JS; }
                    public void process() { }
                }.runTask().join();
            }
            Path output = new ClosureTask(root, context, LOG).runTask().join();
            return Files.readString(output.resolve("app.js"));
        }
    }

    private JarDependency scriptJar(String name, Dependency... dependencies) throws IOException {
        Path file = directory.resolve(name + ".jar");
        if (Files.notExists(file)) {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
                zip.putNextEntry(new ZipEntry(name + ".js"));
                zip.write(("window.alert('" + name + "');").getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return jarDependency(name, "1", file, dependencies);
    }

    /** Runs a source stage and a compiled stage of every module, dependencies first; returns those not cached. */
    private List<String> build(ReactorDependency root) throws IOException {
        TaskInput.clearCache();
        try (BuildContext context = context()) {
            return build(root, context);
        }
    }

    private List<String> build(ReactorDependency root, BuildContext context) {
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
        return jarDependency(id, version, file, dependencies);
    }

    private JarDependency jarDependency(String id, String version, Path file, Dependency... dependencies) {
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
