package oto.movietracker.repositories;

/** Makes the pattern for a {@code LIKE ... ESCAPE '!'} from a text typed by a user. */
public final class LikePattern {

    private LikePattern() {
    }

    /**
     * In LIKE, {@code %} means any text and {@code _} any character. With {@code !} in front they are normal characters.
     * No text gives {@code %}, which finds everything.
     */
    public static String contains(String text) {
        if (text == null || text.isBlank()) {
            return "%";
        }
        String escaped = text.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }
}
