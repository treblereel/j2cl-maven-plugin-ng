package org.treblereel.j2cl.plugin.context;

import org.treblereel.j2cl.plugin.model.Dependency;
import org.treblereel.j2cl.plugin.task.TaskInput;

/** The steps every build and every watch rebuild runs, in this order, before its first task starts. */
public final class BuildPreparation {
    private BuildPreparation() {
    }

    public static void prepare(Dependency root, BuildContext context) {
        DependencyGraph graph = DependencyGraph.collect(root);
        JarHashes jarHashes = new JarHashes();
        DependencyFingerprints fingerprints = DependencyFingerprints.of(graph, jarHashes);
        // A task that finished in an earlier build of this context is reused without reading its marker again.
        fingerprints.changedSince(context.dependencyFingerprints()).forEach(TaskInput::clearCacheForDependency);
        context.setDependencyFingerprints(fingerprints);
        ReactorCacheInvalidation.invalidate(graph, context.getOutputDirectory(), jarHashes);
    }
}
