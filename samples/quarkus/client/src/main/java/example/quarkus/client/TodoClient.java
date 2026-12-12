package example.quarkus.client;

import java.util.List;

import example.quarkus.shared.Todo;
import example.quarkus.shared.TodoApi;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.treblereel.gwt.rest.client.RestPromise;

/** The server's REST API. The annotation processor generates {@code TodoClient_RestCaller} from it. */
@Path(TodoApi.TODOS)
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public interface TodoClient {

    @GET
    RestPromise<List<Todo>> list();

    @POST
    RestPromise<Todo> create(Todo todo);

    @PUT
    @Path(TodoApi.BY_ID)
    RestPromise<Todo> update(@PathParam("id") long id, Todo todo);

    @DELETE
    @Path(TodoApi.BY_ID)
    RestPromise<Todo> delete(@PathParam("id") long id);
}
