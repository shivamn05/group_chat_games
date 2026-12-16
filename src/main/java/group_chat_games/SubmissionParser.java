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

    /** Identifies the game header before validating the rest of the copied result. */
    public static String detectGame(String raw) {
        String text = raw == null ? "" : raw;
        if (Pattern.compile("(?i)\\bwordle\\b").matcher(text).find()) return "wordle";
        if (Pattern.compile("(?i)\\bconnections\\b").matcher(text).find()) return "connections";
        if (Pattern.compile("(?i)\\bkrillion\\b").matcher(text).find()) return "krillion";
        if (Pattern.compile("(?i)\\bchainle\\b").matcher(text).find()) return "chainle";
        return null;
    }

    public static GameSubmission parse(String raw) {
        String text = raw == null ? "" : raw.trim();
        Matcher m = WORDLE.matcher(text);
        if (m.find()) {
            boolean win = !m.group(2).equalsIgnoreCase("X");
            int puzzle = number(m.group(1));
            PuzzleNumbers.validate("wordle", puzzle, BusinessTime.puzzleDate("wordle"));
            return new GameSubmission("wordle", puzzle, BusinessTime.puzzleDate("wordle"), null,
                    win ? Integer.valueOf(m.group(2)) : null, null, null, win, raw);
        }
        m = CONNECTIONS.matcher(text);
        if (m.find()) {
            GridStats grid = gridStats(text);
            int rows = grid.rows();
            Matcher mistakes = Pattern.compile("(?i)(\\d+)\\s+mistake").matcher(text);
            int calculatedMistakes = rows - grid.completedCategories();
            int mistakeCount = mistakes.find() ? Integer.parseInt(mistakes.group(1)) : calculatedMistakes;
            if (rows < 4 || rows > 8 || grid.completedCategories() > 4 || mistakeCount != calculatedMistakes) {
                throw new IllegalArgumentException("I couldn't validate the Connections grid. Please paste the result exactly as copied from the game.");
            }
            int puzzle = number(m.group(1));
            PuzzleNumbers.validate("connections", puzzle, BusinessTime.puzzleDate("connections"));
            return new GameSubmission("connections", puzzle, BusinessTime.puzzleDate("connections"), null,
                    null, grid.completedCategories(), mistakeCount, grid.completedCategories() == 4, raw);
        }
        m = KRILLION.matcher(text);
        if (m.find()) {
            int puzzle = number(m.group(1));
            int score = Integer.parseInt(m.group(2));
            if (score > 700) throw new IllegalArgumentException("The Krillion score must be between 0 and 700.");
            PuzzleNumbers.validate("krillion", puzzle, BusinessTime.puzzleDate("krillion"));
            return new GameSubmission("krillion", puzzle, BusinessTime.puzzleDate("krillion"), score, null, null, null, true, raw);
        }
        m = CHAINLE.matcher(text);
        if (m.find()) {
            int puzzle = number(m.group(1));
            int score = number(m.group(2));
            if (score > 5000) throw new IllegalArgumentException("The Chainle score must be between 0 and 5000.");
            PuzzleNumbers.validate("chainle", puzzle, BusinessTime.puzzleDate("chainle"));
            return new GameSubmission("chainle", puzzle, BusinessTime.puzzleDate("chainle"), score, null, null, null, true, raw);
        }
        throw new IllegalArgumentException("I couldn't identify this game. Please paste the result exactly as copied from the game.");
    }

    private static GridStats gridStats(String text) {
        int count = 0;
        int completedCategories = 0;
        for (String line : text.split("\\R")) {
            int[] colors = line.codePoints().filter(SubmissionParser::isColor).toArray();
            if (colors.length == 4) {
                count++;
                if (colors[0] == colors[1] && colors[1] == colors[2] && colors[2] == colors[3]) completedCategories++;
            }
        }
        return new GridStats(count, completedCategories);
    }
    private static boolean isColor(int c) { return c == 0x1F7E8 || c == 0x1F7E6 || c == 0x1F7E9 || c == 0x1F7EA || c == 0x1F7E7 || c == 0x2B1C || c == 0x1F7E5; }
    private record GridStats(int rows, int completedCategories) {}
    private static int number(String value) { return Integer.parseInt(value.replace(",", "")); }
}
