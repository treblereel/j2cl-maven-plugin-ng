package org.treblereel.j2cl.plugin.context;

import org.treblereel.j2cl.plugin.model.Dependency;

/** The steps every build and every watch rebuild runs, in this order, before its first task starts. */
public final class BuildPreparation {
    private BuildPreparation() {
    }

    public static void prepare(Dependency root, BuildContext context) {
        DependencyGraph graph = DependencyGraph.collect(root);
        context.setDependencyFingerprints(DependencyFingerprints.of(graph, new JarHashes()));
        ReactorCacheInvalidation.invalidate(graph, context.getOutputDirectory());
    }
}
