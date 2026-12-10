package group_chat_games;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses the normal copy/share text produced by the four games. */
public final class SubmissionParser {
    private SubmissionParser() {}
    private static final Pattern WORDLE = Pattern.compile("(?i)wordle\\s+#?([0-9,]+).*?([1-6Xx])/6", Pattern.DOTALL);
    private static final Pattern CONNECTIONS = Pattern.compile("(?i)connections.*?(?:puzzle\\s*)?#?([0-9,]+)", Pattern.DOTALL);
    private static final Pattern KRILLION = Pattern.compile("(?i)krillion\\s*#?([0-9,]+).*?(?:^|\\R)\\s*([0-9]+)\\s*(?:\\R|$)", Pattern.DOTALL);
    private static final Pattern CHAINLE = Pattern.compile("(?i)chainle\\s*#?([0-9,]+)\\s*[·.]\\s*([0-9,]+)");

    public static GameSubmission parse(String raw) {
        String text = raw == null ? "" : raw.trim();
        Matcher m = WORDLE.matcher(text);
        if (m.find()) {
            boolean win = !m.group(2).equalsIgnoreCase("X");
            return new GameSubmission("wordle", number(m.group(1)), BusinessTime.today(), null,
                    win ? Integer.valueOf(m.group(2)) : null, null, null, win, raw);
        }
        m = CONNECTIONS.matcher(text);
        if (m.find()) {
            int rows = colorRows(text);
            int categories = Math.min(rows, 4);
            Matcher mistakes = Pattern.compile("(?i)(\\d+)\\s+mistake").matcher(text);
            int mistakeCount = mistakes.find() ? Integer.parseInt(mistakes.group(1)) : Math.max(0, rows - 4);
            return new GameSubmission("connections", number(m.group(1)), BusinessTime.today(), null,
                    null, categories, mistakeCount, categories == 4, raw);
        }
        m = KRILLION.matcher(text);
        if (m.find()) return new GameSubmission("krillion", number(m.group(1)), BusinessTime.today(), Integer.valueOf(m.group(2)), null, null, null, true, raw);
        m = CHAINLE.matcher(text);
        if (m.find()) return new GameSubmission("chainle", number(m.group(1)), BusinessTime.today(), number(m.group(2)), null, null, null, true, raw);
        throw new IllegalArgumentException("I couldn't identify this game. Please paste the result exactly as copied from the game.");
    }

    private static int colorRows(String text) {
        int count = 0;
        for (String line : text.split("\\R")) {
            String colors = line.replaceAll("[^🟨🟦🟩🟪🟥⬜🟧]", "");
            if (colors.length() >= 4) count++;
        }
        return count;
    }
    private static int number(String value) { return Integer.parseInt(value.replace(",", "")); }
}
