package org.treblereel.j2cl.plugin.context;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import com.google.common.hash.Hashing;
import com.google.gson.Gson;
import org.treblereel.j2cl.plugin.model.Dependency;
import org.treblereel.j2cl.plugin.model.JarDependency;

/**
 * What each module of one build compiles against: its direct and transitive dependencies, what each of them depends
 * on in turn and in which order, and the contents of those that are jars. The order is part of it because it decides
 * the order of the classpath and of the scripts given to Closure. A dependency that loses one of its own dependencies changes
 * the fingerprint of every module above it, even when those modules still see the same set of jars. Computed before the first task starts and only read afterwards, so tasks need no locking.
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
            Map<String, List<Object>> contents = new TreeMap<>();
            for (Dependency dependency : graph.dependenciesOf(module.key())) {
                contents.put(dependency.key(), List.of(dependency instanceof JarDependency jar ? jarHashes.of(jar) : "",
                        List.copyOf(graph.directDependenciesOf(dependency.key()))));
            }
            fingerprints.put(module.key(), contents.isEmpty() ? "" : Hashing.sha256()
                    .hashString(new Gson().toJson(List.of(graph.directDependenciesOf(module.key()), contents)),
                            StandardCharsets.UTF_8).toString());
        }
        return new DependencyFingerprints(Map.copyOf(fingerprints));
    }

    /** The keys of the modules whose fingerprint differs from the one they had in the previous build, if any. */
    Set<String> changedSince(DependencyFingerprints previous) {
        if (previous.fingerprints == null) {
            return Set.of();
        }
        return fingerprints.entrySet().stream()
                .filter(entry -> !entry.getValue().equals(previous.fingerprints.get(entry.getKey())))
                .map(Map.Entry::getKey).collect(Collectors.toSet());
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
