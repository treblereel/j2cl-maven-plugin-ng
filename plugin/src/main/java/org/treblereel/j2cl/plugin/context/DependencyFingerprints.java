package org.treblereel.j2cl.plugin.context;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import com.google.common.hash.Hashing;
import com.google.gson.Gson;
import org.treblereel.j2cl.plugin.model.Dependency;
import org.treblereel.j2cl.plugin.model.JarDependency;

/**
 * What each module of one build compiles against: the set of its direct and transitive dependencies and the contents
 * of those that are jars. Computed before the first task starts and only read afterwards, so tasks need no locking.
 * The contents of reactor modules aren't covered: {@link ReactorCacheInvalidation} tracks them.
 */
public final class DependencyFingerprints {
    /** For a context whose build was not prepared: no module has a fingerprint. */
    static final DependencyFingerprints NONE = new DependencyFingerprints(null);

    private final Map<String, String> fingerprints;

    private DependencyFingerprints(Map<String, String> fingerprints) {
        this.fingerprints = fingerprints;
    }

    static DependencyFingerprints of(DependencyGraph graph, JarHashes jarHashes) {
        Map<String, String> fingerprints = new HashMap<>();
        for (Dependency module : graph.modules()) {
            Map<String, String> contents = new TreeMap<>();
            for (Dependency dependency : graph.dependenciesOf(module.key())) {
                contents.put(dependency.key(), dependency instanceof JarDependency jar ? jarHashes.of(jar) : "");
            }
            fingerprints.put(module.key(), contents.isEmpty() ? "" : Hashing.sha256()
                    .hashString(new Gson().toJson(contents), StandardCharsets.UTF_8).toString());
        }
        return new DependencyFingerprints(Map.copyOf(fingerprints));
    }

    /** The module's fingerprint, empty if it has no dependencies. */
    public String of(Dependency module) {
        if (fingerprints == null) {
            return "";
        }
        String fingerprint = fingerprints.get(module.key());
        if (fingerprint == null) {
            throw new IllegalStateException(module.key() + " is not part of the prepared build");
        }
        return fingerprint;
    }
}
