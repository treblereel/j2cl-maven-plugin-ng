package org.treblereel.j2cl.plugin.task;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.ElementFilter;
import javax.tools.StandardLocation;

import org.apache.maven.artifact.DefaultArtifact;
import org.apache.maven.artifact.handler.DefaultArtifactHandler;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.DefaultMavenExecutionResult;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.execution.ProjectDependencyGraph;
import org.apache.maven.model.Build;
import org.apache.maven.project.MavenProject;
import org.eclipse.aether.DefaultRepositorySystemSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.treblereel.j2cl.plugin.config.BuildConfig;
import org.treblereel.j2cl.plugin.context.ArtifactResolver;
import org.treblereel.j2cl.plugin.context.BuildContext;
import org.treblereel.j2cl.plugin.log.BuildLog;
import org.treblereel.j2cl.plugin.model.Dependency;
import org.treblereel.j2cl.plugin.model.ReactorDependency;
import org.treblereel.j2cl.plugin.tools.AptPath;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Annotation processors of a module see its dependencies through Turbine headers. Crysknife and mapper-json read
 * the private fields of those classes, so the headers must keep them, and each class must reach Turbine once:
 * with a jar next to its header, processors saw whichever copy came first in a HashSet (issue #17).
 */
class TurbinePrivateFieldsTest {
    @TempDir
    Path directory;

    @AfterEach
    void clearTasks() {
        TaskInput.clearCache();
    }

    @Test
    void processorsSeePrivateFieldsOfAClassFromAHeader() throws Exception {
        Path processorClasses = directory.resolve("processor/classes");
        for (Class<?> type : List.of(TurbinePrivateFieldsTest.class, FieldsProcessor.class)) {
            String name = type.getName().replace('.', '/') + ".class";
            Path target = Files.createDirectories(processorClasses.resolve(name).getParent())
                    .resolve(processorClasses.resolve(name).getFileName());
            try (var input = type.getClassLoader().getResourceAsStream(name)) {
                Files.write(target, java.util.Objects.requireNonNull(input).readAllBytes());
            }
        }
        Path model = Files.createDirectories(directory.resolve("lib/src/lib")).resolve("Model.java");
        Files.writeString(model, "package lib; public class Model {"
                + " private String secret; @Deprecated private int injected; public long open;"
                + " private static final int CONSTANT = 1; }");
        Path app = Files.createDirectories(directory.resolve("app/src")).resolve("App.java");
        Files.writeString(app, "public class App {}");

        try (BuildContext context = new BuildContext(project("lib"), config(List.of()), null, null)) {
            TurbineCodeTask lib = new TurbineCodeTask(dependency(project("lib")), context, LOG);
            Path libOutput = Files.createDirectories(lib.outputPath());
            File header = libOutput.resolve("output.jar").toFile();
            lib.doCompile(List.of(model.toString()), Set.of(), List.of(), List.of(), List.of(), header);

            TurbineCodeTask task = new TurbineCodeTask(dependency(project("app")), context, LOG);
            Path output = Files.createDirectories(task.outputPath());
            task.doCompile(List.of(app.toString()), Set.of(header.toString(), processorClasses.toString()),
                    List.of(processorClasses.toString()), List.of(FieldsProcessor.class.getName()),
                    List.of(), output.resolve("output.jar").toFile());

            assertEquals("CONSTANT,injected,open,secret", Files.readString(output.resolve("fields.txt")));
        }
    }

    @Test
    void dependencyJarsReachProcessorsButNotTheClasspath() throws Exception {
        MavenProject app = project("app");
        Path library = Files.writeString(directory.resolve("library.jar"), "fixture");
        DefaultArtifact artifact = new DefaultArtifact("example", "library", "1", "compile", "jar", null,
                new DefaultArtifactHandler("jar"));
        artifact.setFile(library.toFile());
        Path processor = Files.createDirectories(directory.resolve("processor"));
        Path service = processor.resolve("META-INF/services/javax.annotation.processing.Processor");
        Files.createDirectories(service.getParent());
        Files.writeString(service, "example.Processor\n");
        DefaultArtifact processorArtifact = new DefaultArtifact("example", "processor", "1", "provided", "jar",
                null, new DefaultArtifactHandler("jar"));
        processorArtifact.setFile(processor.toFile());
        app.setDependencyArtifacts(Set.of(artifact, processorArtifact));
        ArtifactResolver resolver = new ArtifactResolver(app, null, List.of(), null, session(app), null,
                Map.of(), LOG, false) {
            @Override
            public Collection<Dependency> getDependencies(org.apache.maven.artifact.Artifact ignored) {
                return List.of();
            }
        };

        List<Set<String>> modules = new ArrayList<>();
        List<List<String>> jars = new ArrayList<>();
        try (BuildContext context = new BuildContext(app, config(List.of()), resolver, null)) {
            new TurbineCodeTask(new ReactorDependency(app, resolver), context, LOG) {
                @Override
                protected TaskOutput input(Collection<Dependency> deps, OutputTypes type) {
                    return new TaskOutput(List.of());
                }

                @Override
                protected void doCompile(List<String> sources, Set<String> moduleDependencies,
                                         List<String> annotationProcessorJars, List<String> names,
                                         List<String> opts, File output) {
                    modules.add(moduleDependencies);
                    jars.add(annotationProcessorJars);
                }
            }.process();
        }

        assertTrue(jars.get(0).contains(library.toString()), jars.get(0)::toString);
        assertFalse(modules.get(0).contains(library.toString()), modules.get(0)::toString);
    }

    public static class FieldsProcessor extends AbstractProcessor {
        @Override
        public Set<String> getSupportedAnnotationTypes() { return Set.of("*"); }
        @Override
        public SourceVersion getSupportedSourceVersion() { return SourceVersion.latestSupported(); }
        @Override
        public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
            if (round.processingOver()) return false;
            TypeElement model = processingEnv.getElementUtils().getTypeElement("lib.Model");
            String fields = ElementFilter.fieldsIn(model.getEnclosedElements()).stream()
                    .map(field -> field.getSimpleName().toString()).sorted().collect(Collectors.joining(","));
            try (var writer = processingEnv.getFiler()
                    .createResource(StandardLocation.SOURCE_OUTPUT, "", "fields.txt").openWriter()) {
                writer.write(fields);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            return false;
        }
    }

    private MavenProject project(String name) throws Exception {
        MavenProject project = new MavenProject();
        project.setFile(directory.resolve(name + "/pom.xml").toFile());
        project.setGroupId("example");
        project.setArtifactId(name);
        project.setVersion("1");
        Build build = new Build();
        build.setDirectory(directory.resolve(name + "/target").toString());
        Path sources = Files.createDirectories(directory.resolve(name + "/src"));
        build.setSourceDirectory(sources.toString());
        project.setBuild(build);
        project.setDependencyArtifacts(Set.of());
        project.setArtifacts(Set.of());
        return project;
    }

    private static ReactorDependency dependency(MavenProject project) {
        return new ReactorDependency(project, null) {
            public Collection<Dependency> getDependencies() { return List.of(); }
        };
    }

    private BuildConfig config(List<AptPath> processors) {
        return new BuildConfig(List.of(), List.of(), null, "app.js", directory.toString(), "SIMPLE",
                Map.of(), false, null, false, "ECMASCRIPT_2017", true, "BROWSER", Map.of(), processors)
                .release(17);
    }

    private MavenSession session(MavenProject project) {
        MavenSession session = new MavenSession(null, new DefaultRepositorySystemSession(),
                new DefaultMavenExecutionRequest(), new DefaultMavenExecutionResult());
        session.setAllProjects(List.of(project));
        session.setProjectDependencyGraph((ProjectDependencyGraph) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{ProjectDependencyGraph.class},
                (proxy, method, args) -> List.of()));
        return session;
    }

    private static final BuildLog LOG = (BuildLog) Proxy.newProxyInstance(BuildLog.class.getClassLoader(),
            new Class<?>[]{BuildLog.class}, (proxy, method, args) -> null);
}
