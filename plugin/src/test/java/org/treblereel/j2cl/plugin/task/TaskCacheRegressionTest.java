package org.treblereel.j2cl.plugin.task;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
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
import org.treblereel.j2cl.plugin.log.BuildLog;
import org.treblereel.j2cl.plugin.model.Dependency;
import org.treblereel.j2cl.plugin.model.JarDependency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskCacheRegressionTest {
    @TempDir
    Path directory;

    @AfterEach
    void clearTasks() {
        TaskInput.clearCache();
    }

    @Test
    void replacesCachedJarStagesWhenSnapshotContentsChange() throws Exception {
        Path jar = directory.resolve("lib.jar");
        writeJar(jar, "original");
        JarDependency dependency = dependency(jar);
        try (BuildContext context = context()) {
            Path unzipped = new UnzipTaskInput(dependency, context, LOG).runTask().join();
            Path stripped = new StripSourcesTask(dependency, context, LOG).runTask().join();
            assertTrue(Files.readString(stripped.resolve("Source.java")).contains("original"));
            writeJar(jar, "changed");
            TaskInput.clearCache();
            // Run the downstream stage first, as the real compiler does.
            new StripSourcesTask(dependency, context, LOG).runTask().join();
            assertTrue(Files.readString(unzipped.resolve("Source.java")).contains("changed"));
            assertTrue(Files.readString(stripped.resolve("Source.java")).contains("changed"));
        }
    }

    @Test
    void republishesDeletedAppWithoutRecompilingCachedJavaScript() throws Exception {
        Path jar = directory.resolve("lib.jar");
        writeJar(jar, "original");
        JarDependency dependency = dependency(jar);
        try (BuildContext context = context()) {
            TaskInput optimized = new TaskInput(dependency, context, LOG) {
                public OutputTypes getOutputTypes() { return OutputTypes.OPTIMIZED_JS; }
                public void process() {
                    try {
                        Files.writeString(outputPath().resolve("app.js"), "compiled");
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                }
            };
            Path optimizedPath = optimized.runTask().join().resolve("app.js");
            var modified = Files.getLastModifiedTime(optimizedPath);
            new TaskInput(dependency, context, LOG) {
                public OutputTypes getOutputTypes() { return OutputTypes.TRANSPILED_JS; }
                public void process() { }
            }.runTask().join();
            new FinalTask(dependency, context, LOG).runTask().join();
            Path published = Path.of(context.getConfig().webappDirectory()).resolve("app.js");
            Files.delete(published);
            TaskInput.clearCache();
            new FinalTask(dependency, context, LOG).runTask().join();
            assertEquals("compiled", Files.readString(published));
            assertEquals(modified, Files.getLastModifiedTime(optimizedPath));
        }
    }

    @Test
    void taskSkippedBecauseAnotherModuleFailedRunsInTheNextBuild() throws Exception {
        Path jar = directory.resolve("lib.jar");
        writeJar(jar, "original");
        JarDependency dependency = dependency(jar);
        try (BuildContext context = context()) {
            // Another module failed first: this task is skipped, not run.
            context.markFailed();
            CompletableFuture<Path> skipped = new UnzipTaskInput(dependency, context, LOG).runTask();
            assertTrue(assertThrows(CompletionException.class, skipped::join).getMessage().contains("already failed"));

            // Within the failed build, the skipped result is reused rather than retried.
            assertSame(skipped, new UnzipTaskInput(dependency, context, LOG).runTask());

            // Watch starts the next build after the other module is fixed; its cache keeps this task.
            context.resetFailed();
            Path unzipped = new UnzipTaskInput(dependency, context, LOG).runTask().join();
            assertTrue(Files.readString(unzipped.resolve("Source.java")).contains("original"));
        }
    }

    @Test
    void failedTaskRunsAgainInTheNextBuild() throws Exception {
        Path jar = directory.resolve("lib.jar");
        writeJar(jar, "original");
        JarDependency dependency = dependency(jar);
        AtomicInteger runs = new AtomicInteger();
        try (BuildContext context = context()) {
            Supplier<TaskInput> task = () -> new TaskInput(dependency, context, LOG) {
                public OutputTypes getOutputTypes() { return OutputTypes.OPTIMIZED_JS; }
                public void process() {
                    if (runs.incrementAndGet() == 1) throw new IllegalStateException("compile error");
                }
            };
            assertThrows(CompletionException.class, () -> task.get().runTask().join());
            assertTrue(context.hasFailed());

            context.resetFailed();
            task.get().runTask().join();
            assertEquals(2, runs.get());
        }
    }

    @Test
    void rebuildsCompiledStagesWhenADependencyChangesButKeepsPreparedSources() throws Exception {
        Path libraryJar = directory.resolve("lib.jar");
        Path originalJar = directory.resolve("original.jar");
        Path changedJar = directory.resolve("changed.jar");
        writeJar(libraryJar, "library");
        writeJar(originalJar, "original");
        writeJar(changedJar, "changed");
        JarDependency original = dependency(originalJar, "original", List.of());
        JarDependency changed = dependency(changedJar, "changed", List.of());
        AtomicInteger compiled = new AtomicInteger();
        try (BuildContext context = context()) {
            Consumer<JarDependency> build = dependency -> {
                JarDependency library = dependency(libraryJar, "library", List.of(dependency));
                TaskInput.clearCache();
                BuildPreparation.prepare(library, context);
                new StripSourcesTask(dependency, context, LOG).runTask().join();
                new StripSourcesTask(library, context, LOG).runTask().join();
                new TaskInput(library, context, LOG) {
                    public OutputTypes getOutputTypes() { return OutputTypes.BYTECODE; }
                    public void process() { compiled.incrementAndGet(); }
                }.runTask().join();
            };
            // Both dependencies are cached, so nothing but the library's own marker can tell them apart.
            new StripSourcesTask(changed, context, LOG).runTask().join();
            build.accept(original);
            Path stripped = directory.resolve("j2cl-plugin-cache")
                    .resolve(dependency(libraryJar).key()).resolve("stripped_sources/Source.java");
            var strippedModified = Files.getLastModifiedTime(stripped);
            build.accept(original);
            assertEquals(1, compiled.get());

            build.accept(changed);
            assertEquals(2, compiled.get());
            assertEquals(strippedModified, Files.getLastModifiedTime(stripped));
        }
    }

    private void writeJar(Path jar, String value) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("Source.java"));
            zip.write(("public class Source { public static String value() { return \"" + value + "\"; } }").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }

    private JarDependency dependency(Path jar) {
        return dependency(jar, "library", List.of());
    }

    private JarDependency dependency(Path jar, String artifactId, List<Dependency> dependencies) {
        var artifact = new DefaultArtifact("test", artifactId, "1-SNAPSHOT", "compile", "jar", null, new DefaultArtifactHandler("jar"));
        artifact.setFile(jar.toFile());
        return new JarDependency(artifact, null) {
            public Collection<Dependency> getDependencies() { return dependencies; }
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
