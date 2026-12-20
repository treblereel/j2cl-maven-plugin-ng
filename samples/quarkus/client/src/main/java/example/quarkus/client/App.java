package example.quarkus.client;

import elemental2.dom.DomGlobal;
import elemental2.dom.Element;
import elemental2.dom.HTMLButtonElement;
import elemental2.dom.HTMLElement;
import elemental2.dom.HTMLInputElement;
import example.quarkus.shared.Todo;
import example.quarkus.shared.TodoRules;
import jsinterop.base.Js;
import org.treblereel.gwt.rest.client.RestConfig;
import org.treblereel.j2cl.processors.annotations.GWT3EntryPoint;

/** Connects the page in {@code public/index.html} to the REST API. */
public class App {

    private final TodoClient client = new TodoClient_RestCaller(RestConfig.builder().build());

    private HTMLInputElement title;
    private HTMLElement list;
    private HTMLElement message;

    @GWT3EntryPoint
    public void onLoad() {
        Element form = DomGlobal.document.getElementById("new-todo");
        if (form == null) {
            return; // j2cl:test starts the application too, on a page without its elements.
        }
        title = Js.uncheckedCast(DomGlobal.document.getElementById("title"));
        list = Js.uncheckedCast(DomGlobal.document.getElementById("todos"));
        message = Js.uncheckedCast(DomGlobal.document.getElementById("message"));

        form.addEventListener("submit", event -> {
            event.preventDefault();
            add();
        });
        client.list()
                .then(todos -> todos.forEach(this::show))
                .catchError(this::fail);
    }

    private void add() {
        String error = TodoRules.checkTitle(title.value);
        message.textContent = error == null ? "" : error;
        if (error != null) {
            return;
        }
        client.create(new Todo(title.value))
                .then(created -> {
                    show(created);
                    title.value = "";
                })
                .catchError(this::fail);
    }

    private void show(Todo todo) {
        HTMLInputElement done = create("input");
        done.type = "checkbox";
        done.checked = todo.isDone();

        HTMLElement text = create("span");
        text.textContent = todo.getTitle();

        HTMLElement label = create("label");
        label.append(done, text);

        HTMLButtonElement delete = create("button");
        delete.type = "button";
        delete.textContent = "Delete";
        delete.setAttribute("aria-label", "Delete " + todo.getTitle());

        HTMLElement row = create("li");
        row.append(label, delete);
        list.append(row);

        done.addEventListener("change", event -> {
            todo.setDone(done.checked);
            client.update(todo.getId(), todo)
                    .then(updated -> message.textContent = "")
                    .catchError(error -> {
                        todo.setDone(!todo.isDone());
                        done.checked = todo.isDone();
                        fail(error);
                    });
        });
        delete.addEventListener("click", event -> client.delete(todo.getId())
                .then(deleted -> row.remove())
                .catchError(this::fail));
    }

    private void fail(Throwable error) {
        message.textContent = "Request failed: " + error.getMessage();
    }

    private static <E extends Element> E create(String tag) {
        return Js.uncheckedCast(DomGlobal.document.createElement(tag));
    }
}
