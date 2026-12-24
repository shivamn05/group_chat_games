package group_chat_games;

import java.util.List;

/** Games supported by the bot and their stable database codes. */
public enum Game {
    WORDLE("wordle", "🟩 Wordle"),
    CONNECTIONS("connections", "🟪 Connections"),
    KRILLION("krillion", "🦐 Krillion"),
    CHAINLE("chainle", "🔗 Chainle");

    private final String code;
    private final String title;

    Game(String code, String title) {
        this.code = code;
        this.title = title;
    }

    public String code() { return code; }
    public String title() { return title; }

    public String dailyOrder() {
        return switch (this) {
            case WORDLE -> "CASE WHEN is_win = 1 THEN 0 ELSE 1 END, guesses IS NULL, guesses ASC, submitted_at ASC";
            case CONNECTIONS -> "categories_solved DESC, mistakes ASC, submitted_at ASC";
            case KRILLION, CHAINLE -> "score DESC, submitted_at ASC";
        };
    }

    public int wordlePoints(int guesses) {
        if (this != WORDLE) throw new IllegalStateException("Wordle scoring requested for " + code);
        return guesses <= 2 ? 3 : guesses <= 4 ? 2 : 1;
    }

    public static boolean isKnown(String code) {
        for (Game game : values()) if (game.code.equals(code)) return true;
        return false;
    }

    public static List<String> codes() {
        return List.of(WORDLE.code, CONNECTIONS.code, KRILLION.code, CHAINLE.code);
    }

    public static Game fromCode(String code) {
        for (Game game : values()) if (game.code.equals(code)) return game;
        throw new IllegalArgumentException("Unknown game: " + code);
    }
}
