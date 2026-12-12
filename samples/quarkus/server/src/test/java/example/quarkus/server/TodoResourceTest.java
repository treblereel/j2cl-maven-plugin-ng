package example.quarkus.server;

import example.quarkus.shared.Todo;
import example.quarkus.shared.TodoApi;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static io.restassured.RestAssured.when;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

@QuarkusTest
class TodoResourceTest {

    private static final String BY_ID = TodoApi.TODOS + TodoApi.BY_ID;

    @Test
    void createsUpdatesAndDeletesATodo() {
        Todo todo = given().contentType(ContentType.JSON).body(new Todo("Write a sample"))
                .when().post(TodoApi.TODOS)
                .then().statusCode(200).body("title", is("Write a sample")).body("done", is(false))
                .extract().as(Todo.class);
        int id = (int) todo.getId();

        todo.setDone(true);
        given().contentType(ContentType.JSON).body(todo)
                .when().put(BY_ID, id)
                .then().statusCode(200).body("done", is(true));
        when().get(TodoApi.TODOS).then().statusCode(200).body("id", hasItem(id));

        when().delete(BY_ID, id).then().statusCode(200).body("id", is(id));
        when().get(TodoApi.TODOS).then().body("id", not(hasItem(id)));
        when().delete(BY_ID, id).then().statusCode(404);
    }

    @Test
    void appliesTheSharedRules() {
        given().contentType(ContentType.JSON).body(new Todo(" "))
                .when().post(TodoApi.TODOS)
                .then().statusCode(400);
    }

    @Test
    void servesTheClient() {
        when().get("/").then().statusCode(200).body(containsString("todo.js"));
        when().get("/todo.js").then().statusCode(200).header("Cache-Control", containsString("max-age=0"));
        when().get("/todo.css").then().statusCode(200);
    }
}
