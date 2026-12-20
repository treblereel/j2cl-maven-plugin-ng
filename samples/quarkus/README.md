# J2CL + Quarkus

A todo application written in Java on both sides: J2CL compiles the client to JavaScript, and Quarkus serves it
together with the REST API. Copy this directory to start your own project; it uses released versions only and does
not depend on the rest of this repository.

| Module | Contents |
|--------|----------|
| `shared` | The `Todo` class, the title rules and the REST paths. Used by both sides |
| `client` | The page (`public/index.html`), the UI (`App`) and the REST client (`TodoClient`), built with `j2cl-maven-plugin` |
| `server` | The Quarkus application (`TodoResource`). Its jar contains the compiled client |

The annotation processor of [jakarta4g-rest](https://central.sonatype.com/artifact/org.treblereel.gwt.jakarta.rest/api)
generates the implementation of `TodoClient`, and
[mapper-json](https://github.com/treblereel/mapper-json) generates the JSON mappers it needs.

## Run

Requires Java 21+ and Maven 3.9.11+.

```bash
mvn clean package
java -jar server/target/quarkus-app/quarkus-run.jar
```

Open <http://localhost:8080>. Todos are kept in memory, so they are gone after a restart.

## Develop

Start the client first and wait for `Watching for changes...`:

```bash
mvn clean j2cl:watch
```

Then start the server in a second terminal:

```bash
mvn quarkus:dev -pl server -am
```

Edit a file and reload the page. `j2cl:watch` rebuilds the client, Quarkus restarts the server when needed, and a
change in `shared` reaches both.

Keep `-pl server -am`: without it `quarkus:dev` also builds the client, in the directory `j2cl:watch` is using.

## Things to know when you extend it

- **Fields of classes in `shared` that are sent as JSON must not be `private`.** The J2CL plugin gives the client's
  annotation processors the classes of other modules without private members. The mapper would leave those fields out
  without an error, and the server would receive `{}`. `TodoJsonTest` checks this for `Todo`.
- `TodoClient` is in `client`, not in `shared`: the server would take its generated implementation for a REST resource.
- REST methods cannot return `RestPromise<Void>`, so `DELETE` returns the deleted todo.
- `todo.js` has the same name in every build. `application.properties` therefore makes browsers check for a new version
  each time, instead of reusing the file for a day, which is the Quarkus default.
