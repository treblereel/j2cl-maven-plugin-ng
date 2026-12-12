package org.treblereel.j2cl.plugin.model;

import org.apache.maven.artifact.DefaultArtifact;
import org.apache.maven.artifact.handler.DefaultArtifactHandler;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.treblereel.j2cl.plugin.task.ClosureBundleTask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * The key names a dependency's cache directory, its tasks and its BUNDLE_JAR bundle, so two artifacts
 * must never share one.
 */
class DependencyKeyTest {

    @Test
    void hyphensInGroupAndArtifactDoNotCollide() {
        assertDistinct(jar("io.github.foo-bar", "lib", "1.0", null), jar("io.github.foo", "bar-lib", "1.0", null));
    }

    @Test
    void hyphensInArtifactAndVersionDoNotCollide() {
        assertDistinct(jar("g", "lib-core", "1.0", null), jar("g", "lib", "core-1.0", null));
    }

    @Test
    void classifierDoesNotCollideWithVersion() {
        assertDistinct(jar("g", "a", "1.0", "jszip"), jar("g", "a", "1.0-jszip", null));
    }

    @Test
    void reactorModuleAndJarOfSameCoordinatesShareKey() {
        assertEquals(jar("g", "a", "1.0", null).key(), reactor("g", "a", "1.0").key());
    }

    @Test
    void testModuleDoesNotCollideWithTestClassifier() {
        ReactorDependency main = reactor("g", "a", "1.0");
        Dependency tests = new TestReactorDependency(main.getMavenProject(), null, main);
        assertDistinct(tests, jar("g", "a", "1.0", "test"));
        assertDistinct(tests, jar("g", "a", "1.0", "tests"));
    }

    @Test
    void keyStaysReadable() {
        assertEquals("org.example~lib~1.0-SNAPSHOT", jar("org.example", "lib", "1.0-SNAPSHOT", null).key());
        assertEquals("org.example~lib~1.0~jszip", jar("org.example", "lib", "1.0", "jszip").key());
    }

    private static void assertDistinct(Dependency first, Dependency second) {
        assertNotEquals(first.key(), second.key());
        assertNotEquals(ClosureBundleTask.bundleFileName(first), ClosureBundleTask.bundleFileName(second));
    }

    private static JarDependency jar(String groupId, String artifactId, String version, String classifier) {
        return new JarDependency(new DefaultArtifact(groupId, artifactId, version, "compile", "jar", classifier,
                new DefaultArtifactHandler("jar")), null);
    }

    private static ReactorDependency reactor(String groupId, String artifactId, String version) {
        MavenProject project = new MavenProject();
        project.setGroupId(groupId);
        project.setArtifactId(artifactId);
        project.setVersion(version);
        return new ReactorDependency(project, null);
    }
}
