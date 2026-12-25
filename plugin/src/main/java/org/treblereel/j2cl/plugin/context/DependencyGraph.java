package org.treblereel.j2cl.plugin.context;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.treblereel.j2cl.plugin.model.Dependency;

/** An immutable snapshot of the modules of one build and of how they depend on each other. */
public final class DependencyGraph {
    private final Map<String, Dependency> modules;
    private final Map<String, Set<String>> dependencies;
    private final Map<String, Set<String>> consumers;

    private DependencyGraph(Map<String, Dependency> modules, Map<String, Set<String>> dependencies,
                            Map<String, Set<String>> consumers) {
        this.modules = Collections.unmodifiableMap(modules);
        this.dependencies = dependencies;
        this.consumers = consumers;
    }

    /** Walks everything the root depends on, asking each module for its dependencies once. */
    public static DependencyGraph collect(Dependency root) {
        Map<String, Dependency> modules = new LinkedHashMap<>();
        Map<String, Set<String>> dependencies = new HashMap<>();
        Map<String, Set<String>> consumers = new HashMap<>();
        collect(root, modules, dependencies, consumers);
        return new DependencyGraph(modules, dependencies, consumers);
    }

    private static void collect(Dependency module, Map<String, Dependency> modules,
                                Map<String, Set<String>> dependencies, Map<String, Set<String>> consumers) {
        if (modules.putIfAbsent(module.key(), module) != null) {
            return;
        }
        for (Dependency dependency : module.getDependencies()) {
            dependencies.computeIfAbsent(module.key(), key -> new LinkedHashSet<>()).add(dependency.key());
            consumers.computeIfAbsent(dependency.key(), key -> new LinkedHashSet<>()).add(module.key());
            collect(dependency, modules, dependencies, consumers);
        }
    }

    public Collection<Dependency> modules() {
        return modules.values();
    }

    /** The modules the given one depends on, directly or transitively. */
    public List<Dependency> dependenciesOf(String key) {
        return reachable(List.of(key), dependencies).stream().map(modules::get).toList();
    }

    /** The keys of the modules the given one depends on directly, in the order it declares them. */
    public Set<String> directDependenciesOf(String key) {
        return Collections.unmodifiableSet(dependencies.getOrDefault(key, Set.of()));
    }

    /** The keys of the modules that depend on any of the given ones, directly or transitively. */
    public Set<String> consumersOf(Collection<String> keys) {
        return reachable(keys, consumers);
    }

    private static Set<String> reachable(Collection<String> start, Map<String, Set<String>> edges) {
        Set<String> result = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        start.forEach(key -> queue.addAll(edges.getOrDefault(key, Set.of())));
        while (!queue.isEmpty()) {
            String key = queue.poll();
            if (result.add(key)) {
                queue.addAll(edges.getOrDefault(key, Set.of()));
            }
        }
        return result;
    }
}
