package example.quarkus.server;

import java.util.Collection;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;

import example.quarkus.shared.Todo;
import example.quarkus.shared.TodoApi;
import example.quarkus.shared.TodoRules;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;

/** Keeps the todos in memory; replace the map with a database in a real application. */
@Path(TodoApi.TODOS)
public class TodoResource {

    private static final ConcurrentSkipListMap<Long, Todo> TODOS = new ConcurrentSkipListMap<>();
    private static final AtomicLong IDS = new AtomicLong();

    @GET
    public Collection<Todo> list() {
        return TODOS.values();
    }

    @POST
    public Todo create(Todo todo) {
        check(todo);
        todo.setId(IDS.incrementAndGet());
        TODOS.put(todo.getId(), todo);
        return todo;
    }

    @PUT
    @Path(TodoApi.BY_ID)
    public Todo update(long id, Todo todo) {
        check(todo);
        todo.setId(id);
        if (TODOS.replace(id, todo) == null) {
            throw new NotFoundException();
        }
        return todo;
    }

    @DELETE
    @Path(TodoApi.BY_ID)
    public Todo delete(long id) {
        Todo deleted = TODOS.remove(id);
        if (deleted == null) {
            throw new NotFoundException();
        }
        return deleted;
    }

    private static void check(Todo todo) {
        String error = todo == null ? "Send a todo" : TodoRules.checkTitle(todo.getTitle());
        if (error != null) {
            throw new BadRequestException(error);
        }
    }
}
