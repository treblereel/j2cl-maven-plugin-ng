package example.quarkus.shared;

/** Rules the browser checks before sending a request and the server checks again. */
public final class TodoRules {

    public static final int MAX_TITLE_LENGTH = 60;

    private TodoRules() {
    }

    /** Returns what is wrong with the title, or {@code null} if it is valid. */
    public static String checkTitle(String title) {
        if (title == null || title.trim().isEmpty()) {
            return "Enter a title";
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            return "The title is longer than " + MAX_TITLE_LENGTH + " characters";
        }
        return null;
    }
}
