package org.treblereel.j2cl.plugin.task;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.apache.maven.execution.MavenSession;
import org.treblereel.j2cl.plugin.context.BuildContext;
import org.treblereel.j2cl.plugin.log.BuildLog;
import org.treblereel.j2cl.plugin.model.Dependency;
import org.treblereel.j2cl.plugin.model.JarDependency;
import org.treblereel.j2cl.plugin.model.ReactorDependency;
import org.treblereel.j2cl.plugin.tools.MavenResourceInputs;
import org.treblereel.j2cl.plugin.utils.FileUtils;

public class UnzipTaskInput extends TaskInput {

  private static final String RESOURCES = "unzipped-resources";

  public UnzipTaskInput(Dependency dep, BuildContext buildContext, BuildLog logger) {
    super(dep, buildContext, logger);
  }

  @Override
  public OutputTypes getOutputTypes() {
    return OutputTypes.UNZIPPED_DEPENDENCIES;
  }

  @Override
  public void process() {
    if (!dependency.isSourceMapped()) {
      FileUtils.extractZip(((JarDependency) dependency).bytecodeJar(), outputPath(), dependency);
      return;
    }
    ReactorDependency reactor = (ReactorDependency) dependency;
    try {
      // The source roots and the resources end up in one tree, as they do in a sources jar.
      Map<Path, String> origins = new HashMap<>();
      for (Path root : reactor.getCompileSourceRoots()) {
        merge(root, origins, null);
      }
      // Resources go through maven-filtering, so filtering, includes, excludes and targetPath apply.
      Path resources = getOutputDirectory().resolve(RESOURCES);
      FileUtils.deleteDirectoryRecursive(resources);
      MavenSession session = buildContext.getArtifactResolver() == null
              ? null : buildContext.getArtifactResolver().getMavenSession();
      MavenResourceInputs.copy(reactor.getMavenProject(), reactor.getModuleResources(), reactor.isTestResources(),
              session, resources);
      merge(resources, origins, "the module's resources");
      FileUtils.deleteDirectoryRecursive(resources);
    } catch (IOException e) {
      throw new RuntimeException("Failed to copy sources and resources for dependency " + dependency.key(), e);
    }
  }

  /**
   * Copies {@code root} into the output. A path that another root already supplied is an error unless both files
   * have the same content: javac would report a duplicate class, and for other files one copy would win silently.
   */
  private void merge(Path root, Map<Path, String> origins, String origin) throws IOException {
    if (!Files.isDirectory(root)) return;
    List<Path> files;
    try (Stream<Path> walk = Files.walk(root)) {
      files = walk.filter(Files::isRegularFile).sorted().toList();
    }
    Path output = outputPath();
    for (Path file : files) {
      Path relative = root.relativize(file);
      Path target = output.resolve(relative);
      String previous = origins.get(relative);
      String current = origin == null ? file.toString() : origin;
      if (previous != null) {
        if (Files.mismatch(target, file) == -1) continue;
        throw new IllegalStateException(String.format(
                "%s is supplied twice with different content in %s: by %s and by %s",
                relative.toString().replace('\\', '/'), dependency.key(), previous, current));
      }
      Files.createDirectories(target.getParent());
      Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
      origins.put(relative, current);
    }
  }
}
