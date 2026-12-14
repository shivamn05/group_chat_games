package group_chat_games;

import io.github.cdimascio.dotenv.Dotenv;
import java.time.LocalDate;

/** Resolves expected puzzle numbers from an administrator-provided reference point. */
public final class PuzzleNumbers {
    private PuzzleNumbers() {}

    public static Integer expected(String game, LocalDate date) {
        String prefix = game.toUpperCase();
        Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();
        String referenceNumber = value(dotenv, prefix + "_REFERENCE_NUMBER");
        String referenceDate = value(dotenv, prefix + "_REFERENCE_DATE");
        if (referenceNumber == null || referenceDate == null) return null;
        try {
            return Integer.parseInt(referenceNumber) + (int) (date.toEpochDay() - LocalDate.parse(referenceDate).toEpochDay());
        } catch (RuntimeException e) {
            throw new IllegalStateException("Invalid " + prefix + " reference configuration", e);
        }
    }

    private static String value(Dotenv dotenv, String key) {
        String environmentValue = System.getenv(key);
        return environmentValue != null ? environmentValue : dotenv.get(key);
    }

    public static void validate(String game, int submitted, LocalDate date) {
        if (submitted <= 0) throw new IllegalArgumentException("The puzzle number is invalid.");
        Integer expected = expected(game, date);
        if (expected != null && submitted != expected) {
            throw new IllegalArgumentException("This appears to be " + game + " #" + submitted + ", but the expected puzzle is #" + expected + ".");
        }
    }
}
