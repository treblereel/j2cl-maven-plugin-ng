package example.quarkus.server;

import java.nio.file.Path;

import io.quarkus.arc.profile.IfBuildProfile;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.FileSystemAccess;
import io.vertx.ext.web.handler.StaticHandler;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * Serves the output of {@code j2cl:watch} in {@code quarkus:dev}, so reloading the page picks up a rebuilt client.
 * A packaged server leaves this bean out and serves the client from its jar.
 */
@ApplicationScoped
@IfBuildProfile("dev")
public class DevClient {

    void serve(@Observes Router router) {
        String directory = Path.of("../client/target/webapp").toAbsolutePath().normalize().toString();
        router.get().handler(StaticHandler.create(FileSystemAccess.ROOT, directory).setCachingEnabled(false));
    }
}
