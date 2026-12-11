package example.quarkus.client;

import com.google.j2cl.junit.apt.J2clTestInput;
import example.quarkus.shared.Todo;
import example.quarkus.shared.Todo_JsonMapperImpl;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Runs in a browser engine, against the JSON mapper that was generated and compiled to JavaScript. */
@J2clTestInput(TodoJsonTest.class)
public class TodoJsonTest {

    @Test
    public void keepsEveryFieldOfATodo() {
        Todo todo = new Todo("Write a sample");
        todo.setId(7);
        todo.setDone(true);

        Todo copy = Todo_JsonMapperImpl.INSTANCE.fromJSON(Todo_JsonMapperImpl.INSTANCE.toJSON(todo));

        assertEquals(7, copy.getId());
        assertEquals("Write a sample", copy.getTitle());
        assertTrue(copy.isDone());
    }
}
