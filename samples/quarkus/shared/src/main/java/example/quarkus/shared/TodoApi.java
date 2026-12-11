package example.quarkus.shared;

/** Paths of the REST API, used by the server's resource and by the browser's client. */
public final class TodoApi {

    public static final String TODOS = "/api/todos";
    public static final String BY_ID = "/{id}";

    private TodoApi() {
    }
}
