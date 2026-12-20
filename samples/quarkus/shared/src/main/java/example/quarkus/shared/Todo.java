package example.quarkus.shared;

/**
 * A todo item: Jackson maps it on the server, a generated mapper in the browser.
 * <p>
 * The fields must not be private. The J2CL plugin gives the client's annotation processors the classes of
 * this module without private members, and the mapper would silently leave those fields out.
 */
public class Todo {

    long id;
    String title;
    boolean done;

    public Todo() {
    }

    public Todo(String title) {
        this.title = title;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public boolean isDone() {
        return done;
    }

    public void setDone(boolean done) {
        this.done = done;
    }
}
