package org.treblereel.j2cl.plugin.context;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

import org.treblereel.j2cl.plugin.model.JarDependency;

/** Content hashes of the jars of one build; each file is read once. Used by the build's preparing thread only. */
final class JarHashes {
    private final Map<File, String> hashes = new HashMap<>();

    String of(JarDependency jar) {
        return hashes.computeIfAbsent(jar.bytecodeJar(), file -> jar.getHash());
    }
}
