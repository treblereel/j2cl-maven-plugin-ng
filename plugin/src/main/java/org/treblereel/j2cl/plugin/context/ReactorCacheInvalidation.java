package org.treblereel.j2cl.plugin.context;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import org.treblereel.j2cl.plugin.model.BuildStatus;
import org.treblereel.j2cl.plugin.model.Dependency;
import org.treblereel.j2cl.plugin.model.JarDependency;
import org.treblereel.j2cl.plugin.task.TaskInput;

/** Invalidates changed inputs and their consumers before a cached root task can return. */
public final class ReactorCacheInvalidation {
    private ReactorCacheInvalidation() {
    }

    public static Set<String> invalidate(DependencyGraph graph, Path outputDirectory) {
        return invalidate(graph, outputDirectory, new JarHashes());
    }

    static Set<String> invalidate(DependencyGraph graph, Path outputDirectory, JarHashes jarHashes) {
        Set<String> dirty = new LinkedHashSet<>();
        for (Dependency module : graph.modules()) {
            if (hasChanged(module, outputDirectory, jarHashes)) {
                dirty.add(module.key());
            }
        }
        dirty.addAll(graph.consumersOf(List.copyOf(dirty)));
        for (String key : dirty) {
            TaskInput.clearCacheForDependency(key);
            try {
                Files.deleteIfExists(outputDirectory.resolve(key).resolve(".success"));
            } catch (IOException e) {
                throw new UncheckedIOException("Failed to invalidate reactor module " + key, e);
            }
        }
        return Set.copyOf(dirty);
    }

    private static boolean hasChanged(Dependency module, Path outputDirectory, JarHashes jarHashes) {
        Path marker = outputDirectory.resolve(module.key()).resolve(".success");
        if (!Files.isRegularFile(marker)) {
            return true;
        }
        try {
            String hash = module instanceof JarDependency jar ? jarHashes.of(jar) : module.getHash();
            BuildStatus status = new Gson().fromJson(Files.readString(marker), BuildStatus.class);
            return status == null || status.getHash() == null || status.getOutputTypes() == null
                    || !status.getHash().equals(hash);
        } catch (JsonParseException e) {
            return true;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read reactor cache marker " + marker, e);
        }
    }
}
