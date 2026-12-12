package org.treblereel.j2cl.plugin.model;

import java.util.Collection;

import org.apache.maven.artifact.Artifact;

public interface Dependency {

    Collection<Dependency> getDependencies();

    void setDependency(Artifact artifact);

    boolean isSourceMapped();

    String getHash();

    /**
     * Names this dependency's cache directory, its tasks and its BUNDLE_JAR bundle, so it must differ for
     * any two artifacts. Built by {@link #key(String, String, String, String)}.
     */
    String key();

    String groupId();

    String artifactId();

    String version();

    /**
     * Joins coordinates with {@code ~}. Maven does not allow it in a groupId or artifactId, unlike {@code -},
     * so {@code io.github.foo-bar:lib} and {@code io.github.foo:bar-lib} get different keys. It is also safe in
     * file names and URLs.
     */
    static String key(String groupId, String artifactId, String version, String classifier) {
        String key = groupId + "~" + artifactId + "~" + version;
        return classifier == null || classifier.isEmpty() ? key : key + "~" + classifier;
    }

}
