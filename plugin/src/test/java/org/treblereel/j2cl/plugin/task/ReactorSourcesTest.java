package org.treblereel.j2cl.plugin.task;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionException;

import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.DefaultMavenExecutionResult;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.execution.ProjectDependencyGraph;
import org.apache.maven.model.Build;
import org.apache.maven.model.Resource;
import org.apache.maven.project.MavenProject;
import org.eclipse.aether.DefaultRepositorySystemSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.treblereel.j2cl.plugin.config.BuildConfig;
import org.treblereel.j2cl.plugin.context.ArtifactResolver;
import org.treblereel.j2cl.plugin.context.BuildContext;
import org.treblereel.j2cl.plugin.log.BuildLog;
import org.treblereel.j2cl.plugin.model.ReactorDependency;
import org.treblereel.j2cl.plugin.model.TestReactorDependency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The UNZIPPED stage of a reactor module: its source roots and its resources, as maven-resources-plugin copies them. */
class ReactorSourcesTest {
    @TempDir
    Path directory;

    @AfterEach
    void clearTasks() {
        TaskInput.clearCache();
    }

    @Test
    void resourcesAreFilteredSelectedAndPlaced() throws Exception {
        MavenProject app = project();
        app.getProperties().setProperty("api.url", "https://api.example.com");
        Resource filtered = resource(app, "src/main/web", true);
        write(app, "src/main/web/config.js", "var API = '${api.url}';");
        write(app, "src/main/web/notes.txt", "not selected");
        filtered.addInclude("**/*.js");
        filtered.setTargetPath("public");
        Resource raw = resource(app, "src/main/resources", false);
        write(app, "src/main/resources/template.js", "var raw = '${api.url}';");
        write(app, "src/main/resources/secret.properties", "excluded");
        raw.addExclude("**/*.properties");

        Path unzipped = unzip(new ReactorDependency(app, resolver(app)));

        assertEquals("var API = 'https://api.example.com';", Files.readString(unzipped.resolve("public/config.js")));
        assertFalse(Files.exists(unzipped.resolve("public/notes.txt")));
        assertFalse(Files.exists(unzipped.resolve("config.js")));
        assertEquals("var raw = '${api.url}';", Files.readString(unzipped.resolve("template.js")));
        assertFalse(Files.exists(unzipped.resolve("secret.properties")));
        assertTrue(Files.isRegularFile(unzipped.resolve("example/App.java")));
        assertFalse(Files.exists(unzipped.getParent().resolve("unzipped-resources")));
    }

    @Test
    void superSourceInResourcesIsKept() throws Exception {
        MavenProject app = project();
        resource(app, "src/main/resources", false);
        write(app, "src/main/resources/emul/java/lang/NoSuchMethodException.java",
                "package java.lang; public class NoSuchMethodException {}");

        Path unzipped = unzip(new ReactorDependency(app, resolver(app)));

        assertTrue(Files.isRegularFile(unzipped.resolve("emul/java/lang/NoSuchMethodException.java")));
    }

    @Test
    void sourceDirectoryAlsoDeclaredAsResourceIsAccepted() throws Exception {
        MavenProject app = project();
        resource(app, "src/main/java", false);

        Path unzipped = unzip(new ReactorDependency(app, resolver(app)));

        assertTrue(Files.isRegularFile(unzipped.resolve("example/App.java")));
    }

    @Test
    void sameClassInTwoSourceRootsFails() throws Exception {
        MavenProject app = project();
        Path generated = write(app, "target/generated/example/App.java",
                "package example; public class App { int other; }").getParent().getParent();
        ReactorDependency dependency = new ReactorDependency(app, resolver(app));
        dependency.addAdditionalSourceDirectory(generated);

        Exception failure = assertThrows(CompletionException.class, () -> unzip(dependency));
        assertTrue(rootMessage(failure).contains("example/App.java is supplied twice"), rootMessage(failure));
    }

    @Test
    void resourceThatReplacesASourceFails() throws Exception {
        MavenProject app = project();
        resource(app, "src/main/resources", false);
        write(app, "src/main/resources/example/App.java", "package example; public class App { int other; }");

        Exception failure = assertThrows(CompletionException.class,
                () -> unzip(new ReactorDependency(app, resolver(app))));
        assertTrue(rootMessage(failure).contains("the module's resources"), rootMessage(failure));
    }

    @Test
    void testModuleCopiesOnlyTestResources() throws Exception {
        MavenProject app = project();
        resource(app, "src/main/resources", false);
        write(app, "src/main/resources/main.txt", "main");
        Resource test = new Resource();
        test.setDirectory(app.getBasedir().toPath().resolve("src/test/resources").toString());
        test.setFiltering(true);
        app.addTestResource(test);
        app.getProperties().setProperty("greeting", "hello");
        write(app, "src/test/resources/test.txt", "${greeting}");
        ArtifactResolver resolver = resolver(app);

        Path unzipped = unzip(new TestReactorDependency(app, resolver, new ReactorDependency(app, resolver)));

        assertEquals("hello", Files.readString(unzipped.resolve("test.txt")));
        assertFalse(Files.exists(unzipped.resolve("main.txt")));
        assertTrue(Files.isRegularFile(unzipped.resolve("example/AppTest.java")));
    }

    private Path unzip(ReactorDependency dependency) throws Exception {
        BuildConfig config = new BuildConfig(List.of(), List.of(), null, "app.js", directory.toString(),
                "ADVANCED_OPTIMIZATIONS", Map.of(), false, null, false, "ECMASCRIPT_2017", true, "BROWSER",
                Map.of(), List.of());
        try (BuildContext context = new BuildContext(dependency.getMavenProject(), config,
                resolver(dependency.getMavenProject()), null)) {
            return new UnzipTaskInput(dependency, context, LOG).runTask().join();
        }
    }

    private MavenProject project() throws IOException {
        MavenProject project = new MavenProject();
        Path base = Files.createDirectories(directory.resolve("app"));
        project.setFile(base.resolve("pom.xml").toFile());
        project.setGroupId("example");
        project.setArtifactId("app");
        project.setVersion("1");
        Build build = new Build();
        build.setDirectory(base.resolve("target").toString());
        build.setSourceDirectory(base.resolve("src/main/java").toString());
        build.setTestSourceDirectory(base.resolve("src/test/java").toString());
        project.setBuild(build);
        project.addCompileSourceRoot(build.getSourceDirectory());
        project.addTestCompileSourceRoot(build.getTestSourceDirectory());
        project.setDependencyArtifacts(Set.of());
        project.setArtifacts(Set.of());
        project.getProperties().setProperty("project.build.sourceEncoding", "UTF-8");
        write(project, "src/main/java/example/App.java", "package example; public class App {}");
        write(project, "src/test/java/example/AppTest.java", "package example; public class AppTest {}");
        return project;
    }

    private Resource resource(MavenProject project, String folder, boolean filtering) throws IOException {
        Resource resource = new Resource();
        resource.setDirectory(Files.createDirectories(project.getBasedir().toPath().resolve(folder)).toString());
        resource.setFiltering(filtering);
        project.addResource(resource);
        return resource;
    }

    private Path write(MavenProject project, String path, String contents) throws IOException {
        Path file = project.getBasedir().toPath().resolve(path);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, contents);
    }

    private ArtifactResolver resolver(MavenProject project) {
        MavenSession session = new MavenSession(null, new DefaultRepositorySystemSession(),
                new DefaultMavenExecutionRequest(), new DefaultMavenExecutionResult());
        session.setAllProjects(List.of(project));
        session.setCurrentProject(project);
        session.setProjectDependencyGraph((ProjectDependencyGraph) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ProjectDependencyGraph.class}, (proxy, method, args) -> List.of()));
        return new ArtifactResolver(project, null, List.of(), null, session, null, Map.of(), LOG);
    }

    private static String rootMessage(Throwable failure) {
        while (failure.getCause() != null) failure = failure.getCause();
        return String.valueOf(failure.getMessage());
    }

    private static final BuildLog LOG = (BuildLog) Proxy.newProxyInstance(BuildLog.class.getClassLoader(),
            new Class<?>[]{BuildLog.class}, (proxy, method, args) -> null);
}
